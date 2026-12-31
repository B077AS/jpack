//! Bridge mode: `App.exe mcp` connects a program that speaks over standard input and output (an AI client talking MCP, an
//! editor talking LSP) to the running app, which listens on a Unix socket.
//!
//! This run of the stub only copies bytes (unless the bridge's protocol is `mcp`, see `mcp.rs`, which also reads them so as
//! to start the app only when a tool is called). It returns before anything an ordinary start does: it takes no install lock (a
//! client's session lasts hours, and an update must still be swapped in), it applies no update, and it decides nothing about
//! whether a new release is healthy. It never writes anything of its own to standard output.
//!
//! When nothing listens the app is started, outside this process's tree: a client may kill the whole tree when it is done
//! with the bridge, and the app must survive that. An app that was told to turn bridges off says so with a file next to the
//! socket (`<socket>.off`), and is then left alone.

use crate::manifest::{self, Bridge};
use std::ffi::OsString;
use std::io::{Read, Write};
use std::net::Shutdown;
use std::path::{Path, PathBuf};
use std::process::{Command, Stdio};
use std::sync::Arc;
use std::time::{Duration, Instant};

/// The first argument of the short-lived run that starts the app and exits at once, so that the app is nobody's child.
pub const DETACH: &str = "--jpack-detach";

/// What the app's environment names the socket.
pub const SOCKET_VARIABLE: &str = "JPACK_BRIDGE_SOCKET";
/// The argument that runs the bridge, for the app to show the user.
pub const COMMAND_VARIABLE: &str = "JPACK_BRIDGE";

/// How long an app that was just started is given to listen.
const START_TIMEOUT: Duration = Duration::from_secs(60);
/// How long the app is given to answer what is left once the client has closed its side.
pub(crate) const DRAIN: Duration = Duration::from_secs(3);
/// A Unix socket's path must fit in about 100 bytes.
const MAX_SOCKET_PATH: usize = 100;

/// Runs the bridge for the app installed in `root`; returns the exit code.
pub fn run(name: &str, root: &Path, program: &Path, app_image: Option<&Path>, bridge: &Bridge) -> i32 {
    let socket = socket_path(app_image.unwrap_or(root));
    let name = if name.is_empty() { "the app" } else { name };
    if bridge.protocol.as_deref() == Some("mcp") {
        return crate::mcp::run(name, &socket, program, bridge);
    }
    let stream = match connect(&socket) {
        Ok(stream) => stream,
        Err(_) => match start_and_connect(name, &socket, program, bridge) {
            Ok(stream) => stream,
            Err(message) => {
                let _ = writeln!(std::io::stderr(), "{message}");
                return 1;
            }
        },
    };
    pump(stream)
}

/// Where the app and the bridge meet. It follows from where the app is installed, so every run of the stub finds the same
/// one, whatever the environment of the program that started it.
pub fn socket_path(install: &Path) -> PathBuf {
    let install = std::fs::canonicalize(install).unwrap_or_else(|_| install.to_path_buf());
    let mut identity = install.to_string_lossy().into_owned();
    if cfg!(windows) {
        identity = identity.to_lowercase(); // the same folder, however it was written
    }
    let digest = {
        use sha2::{Digest, Sha256};
        manifest::hex(&Sha256::digest(identity.as_bytes()))
    };
    let short = &digest[..16];
    let folder = socket_folder();
    let path = folder.join(format!("{short}.sock"));
    if path.to_string_lossy().len() <= MAX_SOCKET_PATH {
        path
    } else {
        std::env::temp_dir().join(format!("jpack-{short}")).join("s.sock")
    }
}

fn socket_folder() -> PathBuf {
    #[cfg(windows)]
    let base = std::env::var_os("LOCALAPPDATA")
        .map(PathBuf::from)
        .or_else(|| std::env::var_os("USERPROFILE").map(|home| PathBuf::from(home).join("AppData").join("Local")));
    #[cfg(not(windows))]
    let base = std::env::var_os("HOME").map(|home| PathBuf::from(home).join(".local").join("state"));
    base.unwrap_or_else(std::env::temp_dir).join("jpack").join("sockets")
}

/// Makes the folder of `socket`, for this user only.
pub fn prepare_folder(socket: &Path) -> std::io::Result<()> {
    let Some(folder) = socket.parent() else { return Ok(()) };
    let mut builder = std::fs::DirBuilder::new();
    builder.recursive(true);
    #[cfg(unix)]
    {
        use std::os::unix::fs::DirBuilderExt;
        builder.mode(0o700);
    }
    builder.create(folder)
}

/// The file the app leaves to say that it does not take bridges.
fn turned_off(socket: &Path) -> PathBuf {
    let mut name = socket.as_os_str().to_owned();
    name.push(".off");
    PathBuf::from(name)
}

pub(crate) fn start_and_connect(name: &str, socket: &Path, program: &Path, bridge: &Bridge) -> Result<Stream, String> {
    let off = turned_off(socket);
    let refused = || format!("{name} does not accept this connection: turn it on in {name}'s settings, then connect again.");
    if off.exists() {
        return Err(refused());
    }
    prepare_folder(socket).map_err(|e| format!("{name} could not be started: {e}"))?;
    start_detached(program, bridge).map_err(|e| format!("{name} is not running and could not be started: {e}"))?;
    let timeout = std::env::var("JPACK_BRIDGE_TIMEOUT_MS").ok().and_then(|v| v.parse().ok()).map(Duration::from_millis).unwrap_or(START_TIMEOUT);
    let deadline = Instant::now() + timeout;
    while Instant::now() < deadline {
        std::thread::sleep(Duration::from_millis(100));
        if let Ok(stream) = connect(socket) {
            return Ok(stream);
        }
        if off.exists() {
            return Err(refused());
        }
    }
    Err(format!("{name} was started but did not accept the connection within {} seconds.", timeout.as_secs()))
}

/// Starts `program --jpack-detach <args>`, which starts the app and exits.
fn start_detached(program: &Path, bridge: &Bridge) -> std::io::Result<()> {
    let mut command = Command::new(program);
    command.arg(DETACH).args(&bridge.args).env("JPACK_START", &bridge.entry);
    // What the client put in the environment for itself is not the app's business, and must not reach what the app starts.
    for (key, _) in std::env::vars_os() {
        if is_the_clients(&key.to_string_lossy()) {
            command.env_remove(key);
        }
    }
    command.stdin(Stdio::null()).stdout(Stdio::null()).stderr(Stdio::null());
    detach_from_parent(&mut command)?;
    let status = spawn(&mut command)?.wait()?;
    if status.success() {
        Ok(())
    } else {
        Err(std::io::Error::other(format!("the starter ended with {status}")))
    }
}

fn is_the_clients(variable: &str) -> bool {
    let upper = variable.to_ascii_uppercase();
    ["CLAUDE", "ANTHROPIC_", "OPENAI_", "MCP_", "JPACK_PORT", "JPACK_TOKEN", "JPACK_BRIDGE"].iter().any(|prefix| upper.starts_with(prefix))
}

/// The run started with [`DETACH`]: starts the app with the rest of the arguments and returns without waiting for it.
pub fn detach(program: &Path, args: impl Iterator<Item = OsString>) -> i32 {
    #[cfg(unix)]
    {
        extern "C" {
            fn setsid() -> i32;
        }
        unsafe {
            setsid();
        }
    }
    let mut command = Command::new(program);
    command.args(args).stdin(Stdio::null()).stdout(Stdio::null()).stderr(Stdio::null());
    if detach_from_parent(&mut command).is_err() {
        return 1;
    }
    match spawn(&mut command) {
        Ok(_) => 0,
        Err(e) => {
            let _ = writeln!(std::io::stderr(), "{e}");
            1
        }
    }
}

#[cfg(windows)]
const DETACHED_PROCESS: u32 = 0x0000_0008;
#[cfg(windows)]
const CREATE_NEW_PROCESS_GROUP: u32 = 0x0000_0200;
#[cfg(windows)]
const CREATE_BREAKAWAY_FROM_JOB: u32 = 0x0100_0000;

#[cfg(windows)]
fn detach_from_parent(command: &mut Command) -> std::io::Result<()> {
    use std::os::windows::process::CommandExt;
    // A new process inherits every handle that is marked inheritable, not only its standard streams: the client's pipes
    // would stay open in the app, and the client would never see the end of them.
    #[link(name = "kernel32")]
    extern "system" {
        fn GetStdHandle(which: u32) -> *mut std::ffi::c_void;
        fn SetHandleInformation(handle: *mut std::ffi::c_void, mask: u32, flags: u32) -> i32;
    }
    const HANDLE_FLAG_INHERIT: u32 = 1;
    for which in [-10i32, -11, -12] {
        let handle = unsafe { GetStdHandle(which as u32) };
        if !handle.is_null() && handle as isize != -1 {
            unsafe {
                SetHandleInformation(handle, HANDLE_FLAG_INHERIT, 0);
            }
        }
    }
    command.creation_flags(DETACHED_PROCESS | CREATE_NEW_PROCESS_GROUP | CREATE_BREAKAWAY_FROM_JOB);
    Ok(())
}

#[cfg(not(windows))]
fn detach_from_parent(command: &mut Command) -> std::io::Result<()> {
    use std::os::unix::process::CommandExt;
    command.process_group(0);
    Ok(())
}

/// Spawns; on Windows a job that does not let its processes leave refuses the flag asking for it, so then without it.
fn spawn(command: &mut Command) -> std::io::Result<std::process::Child> {
    match command.spawn() {
        #[cfg(windows)]
        Err(e) if e.raw_os_error() == Some(5) => {
            use std::os::windows::process::CommandExt;
            command.creation_flags(DETACHED_PROCESS | CREATE_NEW_PROCESS_GROUP).spawn()
        }
        other => other,
    }
}

/// Copies both ways until the app closes the connection; returns the exit code.
fn pump(stream: Stream) -> i32 {
    let stream = Arc::new(stream);
    let sending = stream.clone();
    std::thread::spawn(move || {
        let mut input = std::io::stdin().lock();
        let mut buffer = vec![0u8; 64 * 1024];
        loop {
            match input.read(&mut buffer) {
                Ok(0) | Err(_) => break,
                Ok(read) => {
                    if (&*sending).write_all(&buffer[..read]).is_err() {
                        break;
                    }
                }
            }
        }
        let _ = sending.shutdown(Shutdown::Write);
        std::thread::sleep(DRAIN);
        std::process::exit(0);
    });
    let mut output = std::io::stdout().lock();
    let mut buffer = vec![0u8; 64 * 1024];
    loop {
        match (&*stream).read(&mut buffer) {
            Ok(0) => return 0,
            Err(_) => return 1,
            Ok(read) => {
                if output.write_all(&buffer[..read]).and_then(|_| output.flush()).is_err() {
                    return 1;
                }
            }
        }
    }
}

#[cfg(unix)]
pub(crate) type Stream = std::os::unix::net::UnixStream;

#[cfg(unix)]
pub(crate) fn connect(socket: &Path) -> std::io::Result<Stream> {
    std::os::unix::net::UnixStream::connect(socket)
}

/// Windows has Unix sockets, but Rust's standard library does not open them. Once connected, one is a socket like any other,
/// so `TcpStream` reads, writes and shuts it down.
#[cfg(windows)]
pub(crate) type Stream = std::net::TcpStream;

#[cfg(windows)]
pub(crate) fn connect(socket_file: &Path) -> std::io::Result<Stream> {
    use std::os::windows::io::{FromRawSocket, RawSocket};

    #[repr(C)]
    struct SockaddrUn {
        family: u16,
        path: [u8; 108],
    }
    #[link(name = "ws2_32")]
    extern "system" {
        fn WSAStartup(version: u16, data: *mut u64) -> i32;
        fn WSASocketW(family: i32, kind: i32, protocol: i32, info: *const u8, group: u32, flags: u32) -> usize;
        fn connect(socket: usize, address: *const SockaddrUn, length: i32) -> i32;
        fn closesocket(socket: usize) -> i32;
        fn WSAGetLastError() -> i32;
    }
    const AF_UNIX: i32 = 1;
    const SOCK_STREAM: i32 = 1;
    // overlapped, so that reading on one thread does not hold up writing on another; not inherited by what is started
    const WSA_FLAG_OVERLAPPED: u32 = 0x01;
    const WSA_FLAG_NO_HANDLE_INHERIT: u32 = 0x80;

    let bytes = socket_file.to_str().map(str::as_bytes).unwrap_or_default();
    let mut address = SockaddrUn { family: AF_UNIX as u16, path: [0; 108] };
    if bytes.is_empty() || bytes.len() >= address.path.len() {
        return Err(std::io::Error::new(std::io::ErrorKind::InvalidInput, "the socket's path is not usable"));
    }
    address.path[..bytes.len()].copy_from_slice(bytes);
    let mut data = [0u64; 64]; // WSADATA, which nothing here reads
    unsafe {
        let started = WSAStartup(0x0202, data.as_mut_ptr());
        if started != 0 {
            return Err(std::io::Error::from_raw_os_error(started));
        }
        let socket = WSASocketW(AF_UNIX, SOCK_STREAM, 0, std::ptr::null(), 0, WSA_FLAG_OVERLAPPED | WSA_FLAG_NO_HANDLE_INHERIT);
        if socket == usize::MAX {
            return Err(std::io::Error::from_raw_os_error(WSAGetLastError()));
        }
        if connect(socket, &address, std::mem::size_of::<SockaddrUn>() as i32) != 0 {
            let error = std::io::Error::from_raw_os_error(WSAGetLastError());
            closesocket(socket);
            return Err(error);
        }
        Ok(std::net::TcpStream::from_raw_socket(socket as RawSocket))
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn the_socket_follows_from_the_install_folder_alone() {
        let one = socket_path(Path::new("no-such-folder-one"));
        assert_eq!(one, socket_path(Path::new("no-such-folder-one")));
        assert_ne!(one, socket_path(Path::new("no-such-folder-two")));
        assert!(one.to_string_lossy().len() <= MAX_SOCKET_PATH, "{}", one.display());
    }

    #[test]
    fn what_the_client_set_for_itself_is_not_passed_on() {
        for name in ["CLAUDECODE", "ANTHROPIC_API_KEY", "openai_api_key", "MCP_TIMEOUT", "JPACK_TOKEN", "JPACK_BRIDGE_SOCKET"] {
            assert!(is_the_clients(name), "{name}");
        }
        for name in ["PATH", "HOME", "JAVA_HOME", "LOCALAPPDATA", "JPACK_START", "JPACK_DEBUG", "DISPLAY"] {
            assert!(!is_the_clients(name), "{name}");
        }
    }

    #[test]
    fn the_off_file_is_next_to_the_socket() {
        assert_eq!(turned_off(Path::new("a/b.sock")), PathBuf::from("a/b.sock.off"));
    }
}
