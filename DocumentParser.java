import java.io.*;
import java.nio.charset.StandardCharsets;

/**
 * Handles text extraction from different file formats
 */
public class DocumentParser {

    /**
     * Extract text from file based on extension
     */
    public static String extractText(DocumentComparisonServer.FileData file) throws Exception {
        String fileName = file.fileName.toLowerCase();
        
        if (fileName.endsWith(".txt")) {
            return extractFromTxt(file.content);
        } else if (fileName.endsWith(".pdf")) {
            return extractFromPdf(file.content);
        } else {
            throw new Exception("Unsupported file format. Only TXT and PDF are supported.");
        }
    }

    /**
     * Extract text from TXT file
     */
    private static String extractFromTxt(byte[] content) {
        return new String(content, StandardCharsets.UTF_8);
    }

    /**
     * Extract text from PDF file
     * Simple PDF parser - extracts text between stream objects
     */
    private static String extractFromPdf(byte[] content) throws Exception {
        String pdfContent = new String(content, StandardCharsets.ISO_8859_1);
        
        // Check if it's a valid PDF
        if (!pdfContent.startsWith("%PDF")) {
            throw new Exception("Invalid PDF file");
        }
        
        StringBuilder extractedText = new StringBuilder();
        
        // Find all text streams in PDF
        int streamStart = 0;
        while ((streamStart = pdfContent.indexOf("stream", streamStart)) != -1) {
            streamStart += 6;
            
            // Find end of stream
            int streamEnd = pdfContent.indexOf("endstream", streamStart);
            if (streamEnd == -1) break;
            
            String streamContent = pdfContent.substring(streamStart, streamEnd);
            
            // Extract text using simple pattern matching
            // Look for text between parentheses or brackets
            extractTextFromStream(streamContent, extractedText);
        }
        
        // If no text found, try alternative method
        if (extractedText.length() == 0) {
            extractedText.append(extractTextAlternative(pdfContent));
        }
        
        String result = extractedText.toString().trim();
        if (result.isEmpty()) {
            throw new Exception("Could not extract text from PDF. It may be an image-based PDF.");
        }
        
        return result;
    }

    /**
     * Extract text from PDF stream
     */
    private static void extractTextFromStream(String stream, StringBuilder output) {
        // Look for text between parentheses (...)
        int pos = 0;
        while ((pos = stream.indexOf('(', pos)) != -1) {
            pos++;
            int end = stream.indexOf(')', pos);
            if (end == -1) break;
            
            String text = stream.substring(pos, end);
            // Clean up text
            text = cleanPdfText(text);
            if (!text.trim().isEmpty()) {
                output.append(text).append(" ");
            }
            pos = end;
        }
        
        // Look for text between brackets [...]
        pos = 0;
        while ((pos = stream.indexOf('[', pos)) != -1) {
            pos++;
            int end = stream.indexOf(']', pos);
            if (end == -1) break;
            
            String text = stream.substring(pos, end);
            text = cleanPdfText(text);
            if (!text.trim().isEmpty()) {
                output.append(text).append(" ");
            }
            pos = end;
        }
    }

    /**
     * Alternative method to extract text from PDF
     */
    private static String extractTextAlternative(String pdfContent) {
        StringBuilder text = new StringBuilder();
        
        // Look for Tj or TJ commands (text showing)
        String[] lines = pdfContent.split("\n");
        for (String line : lines) {
            if (line.contains("Tj") || line.contains("TJ")) {
                int start = line.indexOf('(');
                int end = line.lastIndexOf(')');
                if (start != -1 && end != -1 && start < end) {
                    String extracted = line.substring(start + 1, end);
                    extracted = cleanPdfText(extracted);
                    if (!extracted.trim().isEmpty()) {
                        text.append(extracted).append(" ");
                    }
                }
            }
        }
        
        return text.toString();
    }

    /**
     * Clean extracted PDF text
     */
    private static String cleanPdfText(String text) {
        // Remove escape sequences
        text = text.replace("\\(", "(").replace("\\)", ")");
        text = text.replace("\\n", "\n").replace("\\r", "\r");
        text = text.replace("\\t", "\t");
        
        // Remove PDF encoding artifacts
        text = text.replaceAll("\\\\[0-9]{3}", " ");
        
        // Remove extra whitespace
        text = text.replaceAll("\\s+", " ");
        
        return text;
    }
}

/**
 * Calculates similarity between two text documents
 */
class SimilarityCalculator {

    /**
     * Calculate similarity using Jaccard similarity with word frequency
     */
    public static double calculate(String text1, String text2) {
        // Normalize texts
        text1 = normalize(text1);
        text2 = normalize(text2);
        
        // Split into words
        String[] words1 = text1.split("\\s+");
        String[] words2 = text2.split("\\s+");
        
        // Create word frequency maps
        java.util.Map<String, Integer> freq1 = getWordFrequency(words1);
        java.util.Map<String, Integer> freq2 = getWordFrequency(words2);
        
        // Calculate cosine similarity
        return calculateCosineSimilarity(freq1, freq2);
    }

    /**
     * Normalize text - lowercase and remove punctuation
     */
    private static String normalize(String text) {
        return text.toLowerCase()
                   .replaceAll("[^a-z0-9\\s]", "")
                   .replaceAll("\\s+", " ")
                   .trim();
    }

    /**
     * Create word frequency map
     */
    private static java.util.Map<String, Integer> getWordFrequency(String[] words) {
        java.util.Map<String, Integer> frequency = new java.util.HashMap<>();
        for (String word : words) {
            if (!word.isEmpty() && word.length() > 1) {  // Skip single letters
                frequency.put(word, frequency.getOrDefault(word, 0) + 1);
            }
        }
        return frequency;
    }

    /**
     * Calculate cosine similarity between two frequency maps
     */
    private static double calculateCosineSimilarity(
            java.util.Map<String, Integer> freq1, 
            java.util.Map<String, Integer> freq2) {
        
        // Get all unique words
        java.util.Set<String> allWords = new java.util.HashSet<>();
        allWords.addAll(freq1.keySet());
        allWords.addAll(freq2.keySet());
        
        if (allWords.isEmpty()) {
            return 0.0;
        }
        
        // Calculate dot product and magnitudes
        double dotProduct = 0.0;
        double magnitude1 = 0.0;
        double magnitude2 = 0.0;
        
        for (String word : allWords) {
            int count1 = freq1.getOrDefault(word, 0);
            int count2 = freq2.getOrDefault(word, 0);
            
            dotProduct += count1 * count2;
            magnitude1 += count1 * count1;
            magnitude2 += count2 * count2;
        }
        
        magnitude1 = Math.sqrt(magnitude1);
        magnitude2 = Math.sqrt(magnitude2);
        
        if (magnitude1 == 0 || magnitude2 == 0) {
            return 0.0;
        }
        
        // Return similarity as percentage
        double similarity = (dotProduct / (magnitude1 * magnitude2)) * 100;
        return Math.round(similarity * 100.0) / 100.0;
    }
}