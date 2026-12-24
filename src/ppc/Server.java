package ppc;

import java.io.*;
import java.net.*;
import java.util.concurrent.*;
import javax.net.ssl.*;

/** Dos oyentes y un conjunto acotado de trabajadores. */
public class Server {
    public static void main(String[] args) throws Exception {
        int httpPort = args.length > 0 ? Integer.parseInt(args[0]) : 8080;
        int httpsPort = args.length > 1 ? Integer.parseInt(args[1]) : 8443;
        SSLServerSocket https = (SSLServerSocket) Tls.context("server").getServerSocketFactory().createServerSocket();
        https.setEnabledProtocols(new String[]{"TLSv1.2", "TLSv1.3"});
        https.setNeedClientAuth(true);
        ServerSocket http = new ServerSocket();
        try {
            http.bind(new InetSocketAddress("127.0.0.1", httpPort));
            https.bind(new InetSocketAddress("127.0.0.1", httpsPort));
        } catch (IOException e) { http.close(); https.close(); throw e; }
        ThreadPoolExecutor workers = new ThreadPoolExecutor(8, 8, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(64));
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try { http.close(); https.close(); } catch (IOException ignored) {}
            workers.shutdownNow();
        }));
        System.out.println("HTTP: http://localhost:" + httpPort + "  HTTPS: https://localhost:" + httpsPort);
        new Thread(() -> listen(http, false, workers), "oyente-http").start();
        new Thread(() -> listen(https, true, workers), "oyente-https").start();
    }
    private static void listen(ServerSocket listener, boolean secure, ThreadPoolExecutor workers) {
        while (!listener.isClosed()) {
            try {
                Socket socket = listener.accept();
                try { workers.execute(() -> serve(socket, secure)); }
                catch (RejectedExecutionException e) { socket.close(); }
            } catch (IOException e) { if (!listener.isClosed()) System.err.println(e.getMessage()); }
        }
    }
    private static void serve(Socket socket, boolean secure) {
        try (socket) {
            socket.setSoTimeout(10000);
            if (secure) {
                SSLSocket ssl = (SSLSocket) socket;
                ssl.startHandshake();
                System.out.println("TLS cliente: " + ssl.getSession().getPeerPrincipal());
            }
            try {
                Http.Message message = Http.read(socket.getInputStream(), Http.MAX_BODY);
                System.out.println((secure ? "HTTPS " : "HTTP ") + message.first());
                Shop.Result result = Shop.handle(message, secure);
                Http.response(socket.getOutputStream(), 200, result.html(), result.cookie(), secure);
            } catch (Http.Failure e) { error(socket, e.status, e.getMessage(), secure); }
              catch (SocketTimeoutException e) { error(socket, 408, "Tiempo de espera agotado", secure); }
        } catch (IOException e) { System.err.println("Conexion cerrada: " + e.getMessage()); }
    }
    private static void error(Socket socket, int status, String detail, boolean secure) throws IOException {
        Http.response(socket.getOutputStream(), status, "<!doctype html><html lang='es'><meta charset='utf-8'><title>Error</title><h1>" + status + " " + Http.reason(status) + "</h1><p>" + Http.escape(detail) + "</p><a href='/'>Volver</a></html>", null, secure);
    }
}
