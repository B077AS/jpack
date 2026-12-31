//! Bridge mode for an MCP server (`"protocol": "mcp"` in the manifest's bridge).
//!
//! An AI client starts its servers when it starts itself, long before (if ever) it needs one. A plain byte pipe would have
//! to open the app at that moment. This reads the messages instead: while the app is closed it answers the handshake and
//! the list of tools from a description the app left next to the socket (`<socket>.mcp`), and **only a tool call starts
//! the app**. Once connected it passes everything through. When the app closes, the bridge stays and waits for the next
//! call, so the client keeps its server.
//!
//! The description is `{"protocolVersions": [..], "initialize": {..}, "tools": {..}}`: the versions the app speaks, its
//! `initialize` result without `protocolVersion`, and its `tools/list` result. MCP over standard input and output is one
//! JSON-RPC message per line.

use crate::bridge::{self, Stream};
use serde_json::{json, Value};
use std::io::{BufRead, BufReader, Read, Write};
use std::net::Shutdown;
use std::path::{Path, PathBuf};
use std::sync::mpsc::{self, Receiver, Sender};
use std::sync::Arc;
use std::time::{Duration, Instant};

/// How long the app is given to answer the handshake that is repeated to it.
const HANDSHAKE_TIMEOUT: Duration = Duration::from_secs(30);
const METHOD_NOT_FOUND: i64 = -32601;
const PARSE_ERROR: i64 = -32700;
const NOT_AVAILABLE: i64 = -32000;

/// Where the app describes itself for the time it is not running.
pub fn description_file(socket: &Path) -> PathBuf {
    let mut name = socket.as_os_str().to_owned();
    name.push(".mcp");
    PathBuf::from(name)
}

enum Event {
    Client(Vec<u8>),
    ClientEnded,
    /// A line from the connection with this number; a line of an earlier one is out of date.
    App(u64, Vec<u8>),
    AppEnded(u64),
}

/// A request the app has been given and has not answered.
struct Asked {
    id: Value,
    call: bool,
}

struct Session<'a> {
    name: &'a str,
    socket: &'a Path,
    program: &'a Path,
    bridge: &'a crate::manifest::Bridge,
    events: Sender<Event>,
    app: Option<(u64, Arc<Stream>)>,
    connections: u64,
    /// The client's side of the handshake, repeated to every app this connects to.
    initialize: Option<(Value, Vec<u8>)>,
    initialized: Option<Vec<u8>>,
    asked: Vec<Asked>,
}

/// Runs until the client closes its side; returns the exit code.
pub fn run(name: &str, socket: &Path, program: &Path, bridge: &crate::manifest::Bridge) -> i32 {
    let (events, inbox) = mpsc::channel();
    let client = events.clone();
    std::thread::spawn(move || {
        read_lines(std::io::stdin().lock(), |line| client.send(Event::Client(line)).is_ok());
        let _ = client.send(Event::ClientEnded);
    });
    let mut session = Session { name, socket, program, bridge, events, app: None, connections: 0, initialize: None, initialized: None, asked: Vec::new() };
    while let Ok(event) = inbox.recv() {
        match event {
            Event::Client(line) => session.from_client(line),
            Event::App(number, line) => session.from_app(number, &line),
            Event::AppEnded(number) => session.app_ended(number),
            Event::ClientEnded => return session.finish(&inbox),
        }
    }
    0
}

/// Hands each line (without its end) to `take`, until the input ends or `take` wants no more.
fn read_lines(mut input: impl BufRead, mut take: impl FnMut(Vec<u8>) -> bool) {
    loop {
        let mut line = Vec::new();
        match input.read_until(b'\n', &mut line) {
            Ok(0) | Err(_) => return,
            Ok(_) => {
                while line.last().is_some_and(|&byte| byte == b'\n' || byte == b'\r') {
                    line.pop();
                }
                if !line.is_empty() && !take(line) {
                    return;
                }
            }
        }
    }
}

/// Writes one line to the client. A client that no longer reads has ended the session.
fn answer(line: &[u8]) {
    let mut output = std::io::stdout().lock();
    if output.write_all(line).and_then(|_| output.write_all(b"\n")).and_then(|_| output.flush()).is_err() {
        std::process::exit(1);
    }
}

fn result(id: &Value, result: Value) {
    answer(json!({ "jsonrpc": "2.0", "id": id, "result": result }).to_string().as_bytes());
}

fn error(id: &Value, code: i64, message: &str) {
    answer(json!({ "jsonrpc": "2.0", "id": id, "error": { "code": code, "message": message } }).to_string().as_bytes());
}

/// What a tool call that could not be run comes to: a result, so that the model reads why.
fn failed_call(id: &Value, message: &str) {
    result(id, json!({ "content": [{ "type": "text", "text": message }], "isError": true }));
}

/// The answer to `initialize` from the description: the version the client asked for if the app speaks it, else the newest.
fn initialize_result(description: &Value, request: &Value) -> Option<Value> {
    let versions = description.get("protocolVersions")?.as_array()?;
    let wanted = request.pointer("/params/protocolVersion");
    let version = wanted.filter(|wanted| versions.contains(wanted)).or_else(|| versions.last())?.clone();
    let mut answer = description.get("initialize")?.as_object()?.clone();
    answer.insert("protocolVersion".into(), version);
    Some(Value::Object(answer))
}

fn send(stream: &Stream, line: &[u8]) -> std::io::Result<()> {
    let mut stream = stream;
    stream.write_all(line)?;
    stream.write_all(b"\n")
}

struct Shared(Arc<Stream>);

impl Read for Shared {
    fn read(&mut self, buffer: &mut [u8]) -> std::io::Result<usize> {
        (&*self.0).read(buffer)
    }
}

impl Session<'_> {
    fn description(&self) -> Option<Value> {
        serde_json::from_slice(&std::fs::read(description_file(self.socket)).ok()?).ok()
    }

    fn from_client(&mut self, line: Vec<u8>) {
        let Ok(message) = serde_json::from_slice::<Value>(&line) else {
            return error(&Value::Null, PARSE_ERROR, "not a JSON-RPC message");
        };
        let method = message.get("method").and_then(Value::as_str).unwrap_or_default().to_string();
        let id = message.get("id").filter(|id| !id.is_null()).cloned();
        // an app that is running anyway (the user opened it) gets the messages itself
        if self.app.is_none() {
            if let Ok(stream) = bridge::connect(self.socket) {
                if let Err(e) = self.attach(stream) {
                    let _ = writeln!(std::io::stderr(), "{e}");
                }
            }
        }
        match method.as_str() {
            "initialize" => {
                if let Some(id) = &id {
                    self.initialize = Some((id.clone(), line.clone()));
                    self.initialized = None;
                }
            }
            "notifications/initialized" => self.initialized = Some(line.clone()),
            // a cancelled request is not answered
            "notifications/cancelled" => {
                if let Some(cancelled) = message.pointer("/params/requestId") {
                    self.asked.retain(|asked| &asked.id != cancelled);
                }
            }
            _ => {}
        }
        if let Some((number, stream)) = self.app.clone() {
            if send(&stream, &line).is_ok() {
                if let (Some(id), false) = (&id, method.is_empty()) {
                    self.asked.push(Asked { id: id.clone(), call: method == "tools/call" });
                }
                return;
            }
            self.app_ended(number);
        }
        if let Some(id) = id.filter(|_| !method.is_empty()) {
            self.while_closed(&method, &id, &message, &line);
        }
    }

    /// A request that arrives while the app is closed. Only a tool call opens it.
    fn while_closed(&mut self, method: &str, id: &Value, message: &Value, line: &[u8]) {
        let unknown = || format!("Open {} once, then connect again: it has not described its tools yet.", self.name);
        match method {
            "initialize" => match self.description().and_then(|d| initialize_result(&d, message)) {
                Some(answer) => result(id, answer),
                None => {
                    let _ = writeln!(std::io::stderr(), "{}", unknown());
                    error(id, NOT_AVAILABLE, &unknown());
                }
            },
            "ping" => result(id, json!({})),
            "tools/list" => match self.description().and_then(|d| d.get("tools").cloned()) {
                Some(tools) => result(id, tools),
                None => error(id, NOT_AVAILABLE, &unknown()),
            },
            "tools/call" => match self.open(line) {
                Ok(()) => self.asked.push(Asked { id: id.clone(), call: true }),
                Err(message) => failed_call(id, &message),
            },
            _ => error(id, METHOD_NOT_FOUND, &format!("Method not found: {method}")),
        }
    }

    /// Starts the app, connects and gives it `call`.
    fn open(&mut self, call: &[u8]) -> Result<(), String> {
        let stream = bridge::start_and_connect(self.name, self.socket, self.program, self.bridge)?;
        self.attach(stream)?;
        let (_, stream) = self.app.as_ref().ok_or_else(|| format!("{} closed the connection.", self.name))?;
        send(stream, call).map_err(|e| format!("{} could not be given the call: {e}", self.name))
    }

    /// Takes a new connection: repeats the handshake the client has been through, then reads from it.
    fn attach(&mut self, stream: Stream) -> Result<(), String> {
        let stream = Arc::new(stream);
        let mut input = BufReader::new(Shared(stream.clone()));
        if let Some((id, initialize)) = &self.initialize {
            let refused = |why: String| format!("{} did not accept the connection: {why}", self.name);
            send(&stream, initialize).map_err(|e| refused(e.to_string()))?;
            let _ = stream.set_read_timeout(Some(HANDSHAKE_TIMEOUT));
            loop {
                let mut line = Vec::new();
                match input.read_until(b'\n', &mut line) {
                    Ok(0) => return Err(refused("it closed the connection".into())),
                    Err(e) => return Err(refused(e.to_string())),
                    Ok(_) => {}
                }
                // the client had its answer already: this one stops here
                if serde_json::from_slice::<Value>(&line).is_ok_and(|answer| answer.get("id") == Some(id)) {
                    break;
                }
            }
            let _ = stream.set_read_timeout(None);
            if let Some(initialized) = &self.initialized {
                send(&stream, initialized).map_err(|e| refused(e.to_string()))?;
            }
        }
        self.connections += 1;
        let number = self.connections;
        let events = self.events.clone();
        std::thread::spawn(move || {
            read_lines(input, |line| events.send(Event::App(number, line)).is_ok());
            let _ = events.send(Event::AppEnded(number));
        });
        self.app = Some((number, stream));
        Ok(())
    }

    fn current(&self, number: u64) -> bool {
        self.app.as_ref().is_some_and(|(current, _)| *current == number)
    }

    fn from_app(&mut self, number: u64, line: &[u8]) {
        if !self.current(number) {
            return;
        }
        if let Ok(message) = serde_json::from_slice::<Value>(line) {
            if message.get("method").is_none() {
                self.asked.retain(|asked| Some(&asked.id) != message.get("id"));
            }
        }
        answer(line);
    }

    /// The app closed: what it had not answered is answered here, and the next call starts it again.
    fn app_ended(&mut self, number: u64) {
        if !self.current(number) {
            return;
        }
        if let Some((_, stream)) = self.app.take() {
            let _ = stream.shutdown(Shutdown::Both);
        }
        let message = format!("{} was closed before it answered.", self.name);
        for asked in self.asked.drain(..) {
            if asked.call {
                failed_call(&asked.id, &message);
            } else {
                error(&asked.id, NOT_AVAILABLE, &message);
            }
        }
    }

    /// The client closed its side: the app is given a moment to answer what is left.
    fn finish(mut self, inbox: &Receiver<Event>) -> i32 {
        let Some((_, stream)) = &self.app else { return 0 };
        let _ = stream.shutdown(Shutdown::Write);
        let deadline = Instant::now() + bridge::DRAIN;
        while self.app.is_some() {
            let Some(left) = deadline.checked_duration_since(Instant::now()) else { break };
            match inbox.recv_timeout(left) {
                Ok(Event::App(number, line)) => self.from_app(number, &line),
                Ok(Event::AppEnded(number)) if self.current(number) => break,
                Ok(_) => {}
                Err(_) => break,
            }
        }
        0
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn description() -> Value {
        json!({ "protocolVersions": ["2025-06-18", "2025-11-25"], "initialize": { "serverInfo": { "name": "Demo" } }, "tools": { "tools": [] } })
    }

    #[test]
    fn the_handshake_is_answered_with_the_clients_version_when_the_app_speaks_it() {
        let asked = json!({ "params": { "protocolVersion": "2025-06-18" } });
        let answer = initialize_result(&description(), &asked).unwrap();
        assert_eq!(answer["protocolVersion"], "2025-06-18");
        assert_eq!(answer["serverInfo"]["name"], "Demo");
    }

    #[test]
    fn a_version_the_app_does_not_speak_gets_its_newest() {
        let asked = json!({ "params": { "protocolVersion": "2030-01-01" } });
        assert_eq!(initialize_result(&description(), &asked).unwrap()["protocolVersion"], "2025-11-25");
    }

    #[test]
    fn a_description_that_is_not_one_answers_nothing() {
        assert_eq!(initialize_result(&json!({ "tools": {} }), &json!({})), None);
    }

    #[test]
    fn the_description_is_next_to_the_socket() {
        assert_eq!(description_file(Path::new("a/b.sock")), PathBuf::from("a/b.sock.mcp"));
    }

    #[test]
    fn lines_are_handed_over_without_their_ends() {
        let mut lines = Vec::new();
        read_lines(&b"one\r\n\ntwo\nlast"[..], |line| {
            lines.push(line);
            true
        });
        assert_eq!(lines, [b"one".to_vec(), b"two".to_vec(), b"last".to_vec()]);
    }
}
