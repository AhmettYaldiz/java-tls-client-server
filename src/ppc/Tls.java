package ppc;

import java.io.InputStream;
import java.nio.file.*;
import java.security.KeyStore;
import javax.net.ssl.*;

/** Contexto compartido por el servidor y el cliente; certificados de laboratorio. */
public final class Tls {
    private Tls() {}
    public static SSLContext context(String identity) throws Exception {
        String configuredPassword = System.getenv("PPC_TLS_PASSWORD");
        if (configuredPassword == null || configuredPassword.length() < 6) {
            throw new IllegalStateException("Set PPC_TLS_PASSWORD to a local test password of at least six characters.");
        }
        char[] password = configuredPassword.toCharArray();
        KeyStore keys = KeyStore.getInstance("PKCS12");
        try (InputStream in = Files.newInputStream(Path.of("cert", identity + ".p12"))) {
            keys.load(in, password);
        }
        KeyManagerFactory km = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        km.init(keys, password);
        KeyStore trust = KeyStore.getInstance("PKCS12");
        try (InputStream in = Files.newInputStream(Path.of("cert", "trust.p12"))) {
            trust.load(in, password);
        }
        TrustManagerFactory tm = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        tm.init(trust);
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(km.getKeyManagers(), tm.getTrustManagers(), null);
        return context;
    }
}
