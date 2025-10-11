import com.sun.net.httpserver.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class DocumentComparisonServer {
    private static DatabaseManager dbManager;

    public static void main(String[] args) throws IOException {
        // Initialize database
        dbManager = new DatabaseManager();
        
        // Create HTTP server on port 8080
        HttpServer server = HttpServer.create(new InetSocketAddress(8080), 0);
        
        // Add endpoints
        server.createContext("/compare", new CompareHandler());
        server.createContext("/history", new HistoryHandler());
        
        // Start server
        server.setExecutor(null);
        server.start();
        
        System.out.println("✅ DoubleCheck Server running on http://localhost:8080");
        System.out.println("📁 Ready to compare documents (TXT & PDF supported)");
        System.out.println("💾 Database enabled - all comparisons will be saved");
        
        // Shutdown hook to close database
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.out.println("\n🛑 Shutting down server...");
            dbManager.close();
        }));
    }

    static class CompareHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            // Add CORS headers
            exchange.getResponseHeaders().add("Access-Control-Allow-Origin", "*");
            exchange.getResponseHeaders().add("Access-Control-Allow-Methods", "POST, OPTIONS");
            exchange.getResponseHeaders().add("Access-Control-Allow-Headers", "Content-Type");
            
            // Handle OPTIONS preflight request
            if (exchange.getRequestMethod().equalsIgnoreCase("OPTIONS")) {
                exchange.sendResponseHeaders(200, -1);
                return;
            }
            
            if (!exchange.getRequestMethod().equalsIgnoreCase("POST")) {
                sendResponse(exchange, 405, "{\"error\": \"Only POST method allowed\"}");
                return;
            }

            try {
                // Read the multipart form data
                InputStream input = exchange.getRequestBody();
                String contentType = exchange.getRequestHeaders().getFirst("Content-Type");
                String boundary = contentType.split("boundary=")[1];
                
                // Parse multipart data and get file info
                Map<String, FileData> files = parseMultipartData(input, boundary);
                
                // Get text from both files
                FileData file1 = files.get("file1");
                FileData file2 = files.get("file2");
                
                if (file1 == null || file2 == null) {
                    throw new Exception("Both files are required");
                }
                
                // Extract text based on file type
                String text1 = DocumentParser.extractText(file1);
                String text2 = DocumentParser.extractText(file2);
                
                // Calculate similarity
                double similarity = SimilarityCalculator.calculate(text1, text2);
                
                // Save to database
                dbManager.saveComparison(
                    file1.fileName, file1.content,
                    file2.fileName, file2.content,
                    similarity
                );
                
                // Send response
                String jsonResponse = String.format(
                    "{\"similarity\": %.2f, \"status\": \"success\", \"file1\": \"%s\", \"file2\": \"%s\", \"saved\": true}", 
                    similarity, file1.fileName, file2.fileName
                );
                sendResponse(exchange, 200, jsonResponse);
                
            } catch (Exception e) {
                String errorResponse = "{\"status\": \"error\", \"message\": \"" + e.getMessage() + "\"}";
                sendResponse(exchange, 500, errorResponse);
            }
        }

        private void sendResponse(HttpExchange exchange, int statusCode, String response) throws IOException {
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(statusCode, response.length());
            OutputStream os = exchange.getResponseBody();
            os.write(response.getBytes());
            os.close();
        }

        private Map<String, FileData> parseMultipartData(InputStream input, String boundary) throws IOException {
            Map<String, FileData> files = new HashMap<>();
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            
            // Read all bytes
            byte[] data = input.readAllBytes();
            String content = new String(data, StandardCharsets.ISO_8859_1);
            
            // Split by boundary
            String[] parts = content.split("--" + boundary);
            
            for (String part : parts) {
                if (part.contains("Content-Disposition")) {
                    // Extract field name
                    String fieldName = null;
                    if (part.contains("name=\"file1\"")) {
                        fieldName = "file1";
                    } else if (part.contains("name=\"file2\"")) {
                        fieldName = "file2";
                    }
                    
                    if (fieldName == null) continue;
                    
                    // Extract filename
                    String fileName = "unknown.txt";
                    int fnameStart = part.indexOf("filename=\"");
                    if (fnameStart > 0) {
                        fnameStart += 10;
                        int fnameEnd = part.indexOf("\"", fnameStart);
                        fileName = part.substring(fnameStart, fnameEnd);
                    }
                    
                    // Find where content starts (after empty line)
                    int contentStart = part.indexOf("\r\n\r\n");
                    if (contentStart < 0) contentStart = part.indexOf("\n\n");
                    if (contentStart < 0) continue;
                    
                    contentStart += 4;
                    
                    // Extract content
                    int contentEnd = part.length();
                    if (part.endsWith("\r\n")) contentEnd -= 2;
                    else if (part.endsWith("\n")) contentEnd -= 1;
                    
                    byte[] fileBytes = part.substring(contentStart, contentEnd).getBytes(StandardCharsets.ISO_8859_1);
                    
                    FileData fileData = new FileData();
                    fileData.fileName = fileName;
                    fileData.content = fileBytes;
                    
                    files.put(fieldName, fileData);
                }
            }
            
            return files;
        }
    }

    /**
     * Handler for viewing comparison history
     */
    static class HistoryHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            // Add CORS headers
            exchange.getResponseHeaders().add("Access-Control-Allow-Origin", "*");
            exchange.getResponseHeaders().add("Access-Control-Allow-Methods", "GET, OPTIONS");
            
            if (exchange.getRequestMethod().equalsIgnoreCase("OPTIONS")) {
                exchange.sendResponseHeaders(200, -1);
                return;
            }
            
            if (!exchange.getRequestMethod().equalsIgnoreCase("GET")) {
                sendResponse(exchange, 405, "{\"error\": \"Only GET method allowed\"}");
                return;
            }

            // Get all comparisons
            String history = dbManager.getAllComparisons();
            sendResponse(exchange, 200, history);
        }

        private void sendResponse(HttpExchange exchange, int statusCode, String response) throws IOException {
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(statusCode, response.length());
            OutputStream os = exchange.getResponseBody();
            os.write(response.getBytes());
            os.close();
        }
    }

    /**
     * Simple data class to hold file information
     */
    static class FileData {
        String fileName;
        byte[] content;
    }
}