package ppc;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.net.ssl.*;

/** Cliente de consola. La cookie se mantiene en memoria mientras esta abierto. */
public class Client {
    private final boolean secure;
    private final String host;
    private final int port;
    private String cookie = "";
    public Client(boolean secure, String host, int port) { this.secure = secure; this.host = host; this.port = port; }
    public void request(String method, String path, String data) throws Exception {
        Socket socket;
        if (secure) {
            SSLSocket ssl = (SSLSocket) Tls.context("client").getSocketFactory().createSocket();
            socket = ssl;
            SSLParameters params = ssl.getSSLParameters();
            params.setEndpointIdentificationAlgorithm("HTTPS");
            ssl.setSSLParameters(params);
        } else socket = new Socket();
        try (socket) {
            socket.connect(new InetSocketAddress(host, port), 5000);
            socket.setSoTimeout(10000);
            if (socket instanceof SSLSocket ssl) ssl.startHandshake();
            byte[] body = data.getBytes(StandardCharsets.UTF_8);
            String head = method + " " + path + " HTTP/1.1\r\nHost: " + host + ":" + port
                + "\r\nConnection: close\r\n" + (cookie.isEmpty() ? "" : "Cookie: " + cookie + "\r\n")
                + (method.equals("POST") ? "Content-Type: application/x-www-form-urlencoded\r\nContent-Length: " + body.length + "\r\n" : "") + "\r\n";
            System.out.println("\n--- PETICION ---\n" + head + data);
            OutputStream out = socket.getOutputStream();
            out.write(head.getBytes(StandardCharsets.ISO_8859_1)); out.write(body); out.flush();
            Http.Message response = Http.read(socket.getInputStream(), 1024 * 1024);
            System.out.println("--- RESPUESTA ---\n" + response.first());
            response.headers().forEach((key,value) -> System.out.println(key + ": " + value));
            System.out.println("\n" + new String(response.body(), StandardCharsets.UTF_8));
            String set = response.headers().get("set-cookie");
            if (set != null) cookie = set.split(";", 2)[0];
        }
    }
    public static void main(String[] args) throws Exception {
        boolean secure = args.length > 0 && args[0].equalsIgnoreCase("https");
        String host = args.length > 1 ? args[1] : "localhost";
        int port = args.length > 2 ? Integer.parseInt(args[2]) : (secure ? 8443 : 8080);
        Client client = new Client(secure, host, port);
        if (args.length > 3 && args[3].equals("demo")) {
            client.request("GET", "/carrito", "");
            client.request("POST", "/anadir", "id=libro");
            client.request("POST", "/anadir", "id=teclado");
            client.request("GET", "/carrito", "");
            return;
        }
        Scanner keyboard = new Scanner(System.in);
        while (true) {
            System.out.println("\n1 Producto | 2 Carrito | 3 Añadir | 4 Eliminar | 5 Cantidad | 6 Vaciar | 0 Salir");
            if (!keyboard.hasNextLine()) break;
            String option = keyboard.nextLine().trim();
            if (option.equals("0")) break;
            try {
                if (option.equals("2")) client.request("GET", "/carrito", "");
                else if (option.equals("6")) client.request("POST", "/vaciar", "");
                else if (List.of("1", "3", "4", "5").contains(option)) {
                    System.out.print("Producto (libro, teclado, raton): ");
                    String id = URLEncoder.encode(keyboard.nextLine().trim(), StandardCharsets.UTF_8);
                    if (option.equals("1")) client.request("GET", "/producto?id=" + id, "");
                    else {
                        String route = option.equals("3") ? "/anadir" : option.equals("4") ? "/eliminar" : "/cantidad";
                        String data = "id=" + id;
                        if (option.equals("5")) { System.out.print("Cantidad (1-99): "); data += "&cantidad=" + URLEncoder.encode(keyboard.nextLine().trim(), StandardCharsets.UTF_8); }
                        client.request("POST", route, data);
                    }
                } else System.out.println("Opcion no valida");
            } catch (Exception e) { System.err.println("No se pudo completar: " + e.getMessage()); }
        }
    }
}
