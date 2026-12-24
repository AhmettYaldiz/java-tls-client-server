package ppc;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** No hay sesiones: el carrito solo existe durante esta peticion y en su cookie. */
public final class Shop {
    private Shop() {}
    public record Product(String name, String description) {}
    private static final Map<String,Product> PRODUCTS = Map.of(
        "libro", new Product("Libro", "Cuaderno de ejercicios de redes"),
        "teclado", new Product("Teclado", "Teclado USB para el ordenador"),
        "raton", new Product("Ratón", "Ratón óptico USB"));
    private static final List<String> IDS = List.of("libro", "teclado", "raton");
    public record Result(String html, String cookie) {}

    private static Map<String,Integer> decode(String header, boolean secure) throws Http.Failure {
        String expected = secure ? "carrito_tls" : "carrito_http";
        String value = null;
        for (String part : header.split(";")) {
            String[] pair = part.trim().split("=", 2);
            if (pair[0].equals(expected)) {
                if (value != null || pair.length != 2) throw new Http.Failure(400, "Cookie duplicada o incorrecta");
                value = pair[1];
            }
        }
        Map<String,Integer> cart = new LinkedHashMap<>();
        if (value == null || value.equals("v1")) return cart;
        if (value.length() > 500 || !value.startsWith("v1.")) throw new Http.Failure(400, "Cookie de carrito incorrecta");
        try {
            for (String item : value.substring(3).split("\\.", -1)) {
                String[] pair = item.split("-", -1);
                if (pair.length != 2 || !PRODUCTS.containsKey(pair[0]) || !pair[1].matches("[1-9][0-9]?") || cart.containsKey(pair[0]))
                    throw new IllegalArgumentException();
                cart.put(pair[0], Integer.parseInt(pair[1]));
            }
        } catch (IllegalArgumentException e) { throw new Http.Failure(400, "Cookie de carrito incorrecta"); }
        return cart;
    }
    private static String encode(Map<String,Integer> cart) {
        StringBuilder value = new StringBuilder("v1");
        for (String id : IDS) if (cart.containsKey(id)) value.append('.').append(id).append('-').append(cart.get(id));
        return value.toString();
    }
    public static Result handle(Http.Message request, boolean secure) throws Http.Failure {
        String[] first = request.first().split(" ", -1);
        if (first.length != 3) throw new Http.Failure(400, "Linea inicial incorrecta");
        String method = first[0];
        if (!first[2].equals("HTTP/1.1") && !first[2].equals("HTTP/1.0")) throw new Http.Failure(505, "Version no implementada");
        if (first[2].equals("HTTP/1.1") && request.headers().getOrDefault("host", "").isEmpty()) throw new Http.Failure(400, "Falta Host");
        if (!method.equals("GET") && !method.equals("POST")) throw new Http.Failure(405, "Use GET o POST");
        URI uri;
        try { uri = URI.create(first[1]); } catch (IllegalArgumentException e) { throw new Http.Failure(400, "URI incorrecta"); }
        if (uri.isAbsolute() || uri.getFragment() != null || !first[1].startsWith("/")) throw new Http.Failure(400, "Use una ruta local");
        Map<String,String> params = Http.form(uri.getRawQuery());
        if (method.equals("POST")) {
            if (!request.headers().containsKey("content-length")) throw new Http.Failure(411, "Falta Content-Length");
            if (!request.headers().getOrDefault("content-type", "").split(";",2)[0].trim().equalsIgnoreCase("application/x-www-form-urlencoded"))
                throw new Http.Failure(415, "Use application/x-www-form-urlencoded");
            if (!params.isEmpty()) throw new Http.Failure(400, "Parametros POST solo en el cuerpo");
            params = Http.form(new String(request.body(), StandardCharsets.UTF_8));
        }
        Map<String,Integer> cart = decode(request.headers().getOrDefault("cookie", ""), secure);
        String path = uri.getPath(), operation = "Consulta del carrito", last = "Ninguno";
        if (method.equals("GET")) {
            if (path.equals("/producto")) {
                String id = params.getOrDefault("id", "");
                if (!PRODUCTS.containsKey(id)) throw new Http.Failure(404, "Producto no encontrado");
                operation = "Consulta de producto"; last = PRODUCTS.get(id).name() + ": " + PRODUCTS.get(id).description();
            } else if (!path.equals("/") && !path.equals("/carrito")) {
                if (List.of("/anadir", "/eliminar", "/cantidad", "/vaciar").contains(path)) throw new Http.Failure(405, "Esta operacion requiere POST");
                throw new Http.Failure(404, "Recurso no encontrado");
            }
        } else {
            if (path.equals("/vaciar")) { cart.clear(); operation = "Vaciar carrito"; }
            else if (List.of("/anadir", "/eliminar", "/cantidad").contains(path)) {
                String id = params.getOrDefault("id", "");
                if (!PRODUCTS.containsKey(id)) throw new Http.Failure(404, "Producto no encontrado");
                last = PRODUCTS.get(id).name();
                if (path.equals("/eliminar")) { cart.remove(id); operation = "Eliminar producto"; }
                else if (path.equals("/anadir")) {
                    int amount = cart.getOrDefault(id, 0) + 1;
                    if (amount > 99) throw new Http.Failure(400, "Maximo 99 unidades por producto");
                    cart.put(id, amount); operation = "Añadir producto";
                } else {
                    String amount = params.getOrDefault("cantidad", "");
                    if (!amount.matches("[1-9][0-9]?")) throw new Http.Failure(400, "Cantidad entre 1 y 99");
                    cart.put(id, Integer.parseInt(amount)); operation = "Modificar cantidad";
                }
            } else if (List.of("/", "/producto", "/carrito").contains(path)) throw new Http.Failure(405, "Esta consulta requiere GET");
            else throw new Http.Failure(404, "Recurso no encontrado");
        }
        return new Result(page(cart, operation, last, secure), encode(cart));
    }
    private static String form(String route, String id, String button) {
        return "<form method='post' action='" + route + "'><input type='hidden' name='id' value='" + id + "'>"
            + (route.equals("/cantidad") ? "<input aria-label='Cantidad' name='cantidad' type='number' min='1' max='99' value='1' required>" : "")
            + "<button>" + button + "</button></form>";
    }
    private static String page(Map<String,Integer> cart, String operation, String last, boolean secure) {
        int total = cart.values().stream().mapToInt(Integer::intValue).sum();
        StringBuilder html = new StringBuilder("<!doctype html><html lang='es'><meta charset='utf-8'><meta name='viewport' content='width=device-width,initial-scale=1'><title>Carrito PPC</title><style>body{font:16px system-ui;max-width:900px;margin:35px auto;padding:20px;background:#f4f6f8;color:#152b3b}section{background:white;padding:20px;margin:16px 0;border-radius:10px}table{width:100%;text-align:left}td,th{padding:9px;border-bottom:1px solid #ddd}form{display:inline-block;margin:4px}button{background:#155e75;color:white;border:0;padding:8px;border-radius:5px;cursor:pointer}input[type=number]{width:55px}a{color:#155e75}</style><h1>Carrito de la compra</h1>");
        html.append("<p>Academic HTTP/HTTPS demo · ").append(secure ? "HTTPS / certificado de cliente" : "HTTP").append("</p><section><h2>Resultado</h2><p>Operación: ").append(Http.escape(operation));
        html.append("</p><p>Último producto: ").append(Http.escape(last)).append("</p><p>Unidades en el carrito: <strong id='total'>").append(total).append("</strong></p></section><section><h2>Catálogo</h2><table><tr><th>Producto</th><th>Acciones</th></tr>");
        for (String id : IDS) html.append("<tr><td>").append(PRODUCTS.get(id).name()).append("</td><td><a href='/producto?id=").append(id).append("'>Consultar</a> ").append(form("/anadir", id, "Añadir")).append("</td></tr>");
        html.append("</table></section><section><h2>Tu carrito</h2><a href='/carrito'>Actualizar</a><ul>");
        for (String id : IDS) if (cart.containsKey(id)) html.append("<li>").append(PRODUCTS.get(id).name()).append(" × ").append(cart.get(id)).append(form("/eliminar", id, "Eliminar")).append(form("/cantidad", id, "Cambiar cantidad")).append("</li>");
        if (cart.isEmpty()) html.append("<li>El carrito está vacío.</li>");
        return html.append("</ul><form method='post' action='/vaciar'><button>Vaciar carrito</button></form><p>El estado se conserva en una cookie. HTTP y HTTPS usan carritos separados.</p></section></html>").toString();
    }
}
