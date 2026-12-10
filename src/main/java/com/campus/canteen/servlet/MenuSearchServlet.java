package com.campus.canteen.servlet;

import com.campus.canteen.jdbc.MenuJdbcDao;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.io.PrintWriter;
import java.util.List;

/**
 * A plain Jakarta Servlet, registered at /servlet/menu.
 *
 * <p>The project specification asks for Java Servlets. Spring MVC controllers are built on
 * top of one servlet, but this class uses the servlet API directly: doGet(),
 * request.getParameter(), an explicit status code, and a response written by hand.</p>
 *
 * <p>Try: /servlet/menu?q=dosa</p>
 */
@WebServlet(name = "menuSearchServlet", urlPatterns = "/servlet/menu")
public class MenuSearchServlet extends HttpServlet {

    /** The container creates the servlet, so the DAO is looked up from the Spring context. */
    private MenuJdbcDao dao() {
        return org.springframework.web.context.support.WebApplicationContextUtils
                .getRequiredWebApplicationContext(getServletContext())
                .getBean(MenuJdbcDao.class);
    }

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {

        response.setContentType("application/json;charset=UTF-8");
        response.setCharacterEncoding("UTF-8");

        String term = request.getParameter("q");
        if (term == null) {
            term = "";
        }

        int limit = 20;
        String limitParam = request.getParameter("limit");
        if (limitParam != null) {
            try {
                limit = Math.max(1, Math.min(100, Integer.parseInt(limitParam)));
            } catch (NumberFormatException ignored) {
                // keep the default rather than failing the whole request
            }
        }

        PrintWriter out = response.getWriter();
        try {
            List<MenuJdbcDao.MenuRow> rows = dao().search(term, limit);

            StringBuilder sb = new StringBuilder();
            sb.append("{\"servedBy\":\"MenuSearchServlet (HttpServlet + JDBC)\"");
            sb.append(",\"query\":\"").append(escape(term)).append('"');
            sb.append(",\"count\":").append(rows.size());
            sb.append(",\"results\":[");

            for (int i = 0; i < rows.size(); i++) {
                MenuJdbcDao.MenuRow row = rows.get(i);
                if (i > 0) {
                    sb.append(',');
                }
                sb.append("{\"id\":").append(row.id());
                sb.append(",\"name\":\"").append(escape(row.name())).append('"');
                sb.append(",\"description\":\"").append(escape(row.description())).append('"');
                sb.append(",\"price\":").append(row.price());
                sb.append(",\"veg\":").append(row.veg());
                sb.append(",\"available\":").append(row.available());
                sb.append(",\"stockCount\":").append(row.stockCount());
                sb.append('}');
            }
            sb.append("]}");

            response.setStatus(HttpServletResponse.SC_OK);
            out.write(sb.toString());

        } catch (RuntimeException e) {
            response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            out.write("{\"error\":\"" + escape(String.valueOf(e.getMessage())) + "\"}");
        }
    }

    /** Minimal JSON string escaping, so no JSON library is needed in this servlet. */
    private static String escape(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", " ")
                .replace("\r", "")
                .replace("\t", " ");
    }
}
