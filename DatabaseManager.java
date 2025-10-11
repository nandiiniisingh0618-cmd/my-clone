import java.sql.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Manages SQLite database operations for document comparisons
 */
public class DatabaseManager {
    private static final String DB_URL = "jdbc:sqlite:doublecheck.db";
    private Connection conn;

    public DatabaseManager() {
        try {
            // Load SQLite JDBC driver
            Class.forName("org.sqlite.JDBC");
            
            // Create database connection
            conn = DriverManager.getConnection(DB_URL);
            
            // Create table if it doesn't exist
            createTable();
            
            System.out.println("✅ Database connected successfully");
        } catch (Exception e) {
            System.err.println("❌ Database connection failed: " + e.getMessage());
        }
    }

    /**
     * Create the comparisons table
     */
    private void createTable() throws SQLException {
        String sql = "CREATE TABLE IF NOT EXISTS comparisons (" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                    "file1_name TEXT NOT NULL," +
                    "file1_content BLOB," +
                    "file2_name TEXT NOT NULL," +
                    "file2_content BLOB," +
                    "similarity_percentage REAL NOT NULL," +
                    "timestamp TEXT NOT NULL" +
                    ")";
        
        Statement stmt = conn.createStatement();
        stmt.execute(sql);
        stmt.close();
    }

    /**
     * Save a comparison result to the database
     */
    public void saveComparison(String file1Name, byte[] file1Content, 
                              String file2Name, byte[] file2Content, 
                              double similarity) {
        String sql = "INSERT INTO comparisons (file1_name, file1_content, file2_name, " +
                    "file2_content, similarity_percentage, timestamp) VALUES (?, ?, ?, ?, ?, ?)";
        
        try {
            PreparedStatement pstmt = conn.prepareStatement(sql);
            pstmt.setString(1, file1Name);
            pstmt.setBytes(2, file1Content);
            pstmt.setString(3, file2Name);
            pstmt.setBytes(4, file2Content);
            pstmt.setDouble(5, similarity);
            pstmt.setString(6, getCurrentTimestamp());
            
            pstmt.executeUpdate();
            pstmt.close();
            
            System.out.println("✅ Comparison saved to database");
        } catch (SQLException e) {
            System.err.println("❌ Error saving to database: " + e.getMessage());
        }
    }

    /**
     * Get all comparisons from the database
     */
    public String getAllComparisons() {
        StringBuilder result = new StringBuilder();
        result.append("[");
        
        String sql = "SELECT id, file1_name, file2_name, similarity_percentage, timestamp " +
                    "FROM comparisons ORDER BY id DESC";
        
        try {
            Statement stmt = conn.createStatement();
            ResultSet rs = stmt.executeQuery(sql);
            
            boolean first = true;
            while (rs.next()) {
                if (!first) result.append(",");
                first = false;
                
                result.append("{");
                result.append("\"id\":").append(rs.getInt("id")).append(",");
                result.append("\"file1_name\":\"").append(escapeJson(rs.getString("file1_name"))).append("\",");
                result.append("\"file2_name\":\"").append(escapeJson(rs.getString("file2_name"))).append("\",");
                result.append("\"similarity\":").append(rs.getDouble("similarity_percentage")).append(",");
                result.append("\"timestamp\":\"").append(rs.getString("timestamp")).append("\"");
                result.append("}");
            }
            
            rs.close();
            stmt.close();
        } catch (SQLException e) {
            System.err.println("❌ Error reading from database: " + e.getMessage());
        }
        
        result.append("]");
        return result.toString();
    }

    /**
     * Get comparison details by ID
     */
    public ComparisonRecord getComparisonById(int id) {
        String sql = "SELECT * FROM comparisons WHERE id = ?";
        
        try {
            PreparedStatement pstmt = conn.prepareStatement(sql);
            pstmt.setInt(1, id);
            ResultSet rs = pstmt.executeQuery();
            
            if (rs.next()) {
                ComparisonRecord record = new ComparisonRecord();
                record.id = rs.getInt("id");
                record.file1Name = rs.getString("file1_name");
                record.file1Content = rs.getBytes("file1_content");
                record.file2Name = rs.getString("file2_name");
                record.file2Content = rs.getBytes("file2_content");
                record.similarity = rs.getDouble("similarity_percentage");
                record.timestamp = rs.getString("timestamp");
                
                rs.close();
                pstmt.close();
                return record;
            }
        } catch (SQLException e) {
            System.err.println("❌ Error fetching record: " + e.getMessage());
        }
        
        return null;
    }

    /**
     * Delete a comparison by ID
     */
    public boolean deleteComparison(int id) {
        String sql = "DELETE FROM comparisons WHERE id = ?";
        
        try {
            PreparedStatement pstmt = conn.prepareStatement(sql);
            pstmt.setInt(1, id);
            int rows = pstmt.executeUpdate();
            pstmt.close();
            
            return rows > 0;
        } catch (SQLException e) {
            System.err.println("❌ Error deleting record: " + e.getMessage());
            return false;
        }
    }

    /**
     * Get current timestamp
     */
    private String getCurrentTimestamp() {
        return LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
    }

    /**
     * Escape JSON special characters
     */
    private String escapeJson(String str) {
        if (str == null) return "";
        return str.replace("\\", "\\\\")
                  .replace("\"", "\\\"")
                  .replace("\n", "\\n")
                  .replace("\r", "\\r")
                  .replace("\t", "\\t");
    }

    /**
     * Close database connection
     */
    public void close() {
        try {
            if (conn != null) {
                conn.close();
            }
        } catch (SQLException e) {
            System.err.println("❌ Error closing database: " + e.getMessage());
        }
    }

    /**
     * Record class to hold comparison data
     */
    public static class ComparisonRecord {
        public int id;
        public String file1Name;
        public byte[] file1Content;
        public String file2Name;
        public byte[] file2Content;
        public double similarity;
        public String timestamp;
    }
}