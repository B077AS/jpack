---
title: Your first update
group: Start
position: 120
description: Build a tiny app, install it, publish a second version from your own machine and watch the installed copy update itself.
updated: 2027-01-01
---

The whole cycle, without GitHub and without a server: the release is served from your own machine. It takes a few minutes. The
commands are for Windows; on Linux the platform folder is `linux-x64` and the program has no `.exe`.

<a id="app"></a>

## 1. A tiny app

A Maven project named `hello`, version `1.0.0`, with one class. It shows the installed version, which jpack gives every program it
starts in `JPACK_VERSION`.

```java src/main/java/demo/Hello.java
package demo;

import javax.swing.*;

public class Hello {
    public static void main(String[] args) {
        JFrame window = new JFrame("Hello " + System.getenv("JPACK_VERSION"));
        window.setSize(320, 120);
        window.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        window.setVisible(true);
    }
}
```

Add the plugin. Plain `http://` is accepted only for `localhost` and `127.0.0.1`, which is exactly for trying things out.

```xml pom.xml
<build>
  <plugins>
    <plugin>
      <groupId>io.github.b077as</groupId>
      <artifactId>jpack-maven-plugin</artifactId>
      <version>{{version}}</version>
      <executions>
        <execution>
          <goals><goal>package</goal></goals>
        </execution>
      </executions>
      <configuration>
        <mainClass>demo.Hello</mainClass>
        <updateUrl>http://127.0.0.1:8000</updateUrl>
      </configuration>
    </plugin>
  </plugins>
</build>
```

<a id="install"></a>

## 2. Build and install version 1.0.0

```bash
mvn package
```

Copy the folder `target/jpack/image/windows-x64` somewhere else, for example to `C:\hello-installed`. That is your installation:
the next build overwrites what is in `target`.

<a id="release"></a>

## 3. Publish version 1.1.0

Change the project's version in the pom to `1.1.0`, build again, and serve the release folder with the web server that comes with
the JDK (18 or newer). It wants a full path.

```bash
mvn package
jwebserver -p 8000 -d C:\path\to\hello\target\jpack\release
```

<a id="update"></a>

## 4. Watch it update

1. Start `C:\hello-installed\hello.exe`. The window says **Hello 1.0.0**.
2. Leave it open for a few seconds. Five seconds after the start the stub looks at the update address, and downloads what changed.
3. Close the window. The stub swaps the new files in.
4. Start `hello.exe` again. The window says **Hello 1.1.0**.

`C:\hello-installed\jpack.log` tells what happened, and the web server's output shows which files were fetched.

<a id="next"></a>

## Next

Point `updateUrl` at a real place, see [Releases and hosting](../publishing/releases.md), and choose how updates should feel to your
users: [silent](../flows/silent-updates.md), with [a launcher](../flows/launcher.md) or [inside the app](../flows/in-app.md).
