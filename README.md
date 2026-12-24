# Java TLS Client–Server

Academic Java networking project developed during my Erasmus+ studies at Universidad de Murcia. It demonstrates a local HTTP/HTTPS shopping-cart service with mutual TLS (mTLS), using the Java standard networking and SSL APIs.

## Features

- TCP socket-based client and server
- HTTP request parsing and response handling (GET and POST)
- HTTPS with TLS 1.2/1.3 and mutual certificate authentication
- Cookie-based shopping-cart state with separate HTTP and HTTPS sessions
- Bounded worker pool, timeouts, and basic request validation
- Console client and a simple browser interface

## Project layout

- `src/ppc/` — Java client, server, HTTP parser, shop logic and TLS context
- `src/tools/generar_certificados.py` — generates fresh local test certificates
- `.gitignore` — excludes keys, certificates, build output and local configuration

## Local setup

Requirements: JDK 21 (including javac and keytool), Python 3, and the Python cryptography package.

1. In the repository directory, install the certificate generator dependency: `python -m pip install cryptography`.
2. Set `PPC_TLS_PASSWORD` to a new local test password (at least six characters). The generator and Java processes must use the same environment variable.
3. Run `python src/tools/generar_certificados.py`. This creates a new, ignored `cert/` directory. It refuses to overwrite an existing directory.
4. Compile: `javac -encoding UTF-8 -d build src/ppc/*.java`.
5. Start the server: `java -cp build ppc.Server`.
6. In another terminal with the same environment variable, run the HTTP or HTTPS client: `java -cp build ppc.Client http` or `java -cp build ppc.Client https`.

Default ports are 8080 (HTTP) and 8443 (HTTPS); the listeners bind to loopback. The HTTPS client verifies the server hostname. No existing private keys or certificate stores are included.

## Scope

This is an educational local demonstration, not a production-ready web server. Do not use its generated development CA or keys outside a local test environment. Academic submission materials, screenshots and original credentials are intentionally excluded from this portfolio copy.
