package workers;

import serverCode.Handlers.HanAddMusic;
import serverCode.Requests.ReqAddMusic;
import serverCode.Responses.ResAddMusic;
import serverCode.Services.AddMusic;

import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.util.*;

/**
 * Indexes MEI files stored in a PostgreSQL database by sending them to an HTTP proxy server.
 * <p>
 * Expected arguments:
 * 1. Proxy server host
 * 2. Proxy server port
 * </p>
 * Example usage:
 * {@code java Indexer "localhost" "8080"}
 */
public class Indexer {

    private static final String CHAR_SET = "UTF-8";
    private static final String JDBC_URL = "jdbc:postgresql://"+System.getenv("DB_HOST")+":"+System.getenv("DB_PORT")+"/"+System.getenv("POSTGRES_DB");
    private static final String DB_USER = System.getenv("DB_USER");
    private static final String DB_PASSWORD = System.getenv("DB_PASS");
    private static final String POSTGRE_SQL_JDBC_DRIVER_NOT_FOUND = "PostgreSQL JDBC Driver not found.";

    public static void main(String[] args) {
        if (!loadPostgresDriver()) return;
        processAndIndexFiles();
    }

    static boolean loadPostgresDriver() {
        try {
            Class.forName("org.postgresql.Driver");
            return true;
        } catch (ClassNotFoundException e) {
            System.out.println(POSTGRE_SQL_JDBC_DRIVER_NOT_FOUND);
            e.printStackTrace();
            return false;
        }
    }

    private static void processAndIndexFiles() {
        String sql = "SELECT file_id, file_name, file_content FROM public.\"meiFiles\"";
        try (Connection connection = DriverManager.getConnection(JDBC_URL, DB_USER, DB_PASSWORD);
             Statement stmt = connection.createStatement(); ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                String fileId = rs.getString("file_id");
                String fileName = rs.getString("file_name").trim();
                byte[] fileBytes = rs.getBytes("file_content");
                String fileContent = new String(fileBytes, StandardCharsets.UTF_8);

                System.out.print("Processing " + fileName + ": "); // For result string in if/else down 5 lines

                ReqAddMusic request = new ReqAddMusic(fileName, fileContent, fileId);
                AddMusic addMusic = new AddMusic();
                ResAddMusic response = addMusic.add(request);

                if (!response.isSuccess()) {
                    System.out.println("Failed - " + response.message);
                    System.out.println("Elastic - " + response.getElasticResponse());
                } else {
                    System.out.println("Success");
                }
            }
        } catch (Exception e) {
            System.out.println("General error in processAndIndexFiles: "+e.getMessage());
        }
    }

    public static String getFileByName(String fileName) {
        String sql = "SELECT file_content FROM public.\"meiFiles\" WHERE file_name = '" + fileName + "'";
        try (Connection connection = DriverManager.getConnection(JDBC_URL, DB_USER, DB_PASSWORD);
             Statement stmt = connection.createStatement(); ResultSet rs = stmt.executeQuery(sql)) {
            if (rs.next()) {
                byte[] fileBytes = rs.getBytes("file_content");
                String fileContent = new String(fileBytes, StandardCharsets.UTF_8);
                return fileContent;
            }
        } catch (SQLException e) {
            System.out.println("SQL error in 'getFileByName': "+e.getMessage());
        }
        return null;
    }

    /**
     * This is a more efficient method of getting file content for multiple files instead of selecting one by one
     * @param fileNames the list of fileNames we are selecting
     * @return a map of <fileName, fileContents>
     */
    public static Map<String, String> getFilesByNames(List<String> fileNames) {
        Map<String, String> result = new HashMap<>();
        if (fileNames == null || fileNames.isEmpty()) return result;

        String placeholders = String.join(",", Collections.nCopies(fileNames.size(), "?"));
        String sql = "SELECT file_name, file_content FROM public.\"meiFiles\" WHERE file_name IN (" + placeholders + ")";
        System.out.println("SQL String: "+sql);
        try (Connection connection = DriverManager.getConnection(JDBC_URL, DB_USER, DB_PASSWORD);
             PreparedStatement stmt = connection.prepareStatement(sql)) {

            for (int i = 0; i < fileNames.size(); i++) {
                stmt.setString(i + 1, fileNames.get(i));
            }

            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    String name = rs.getString("file_name").trim();
                    System.out.println("Found " + name + " from sql results");
                    byte[] fileBytes = rs.getBytes("file_content");
                    result.put(name, new String(fileBytes, StandardCharsets.UTF_8));
                }
            }

        } catch (SQLException e) {
            System.out.println("SQL error in 'getFilesByNames': " + e.getMessage());
        }

        System.out.println("Returning map");
        return result;
    }

}
