package com.example.studybot.api;

/**
 * Quản lý toàn bộ nội dung prompt/system instruction của StudyBot.
 */
public class PromptManager {

    // ─────────────────────────────────────────────────────────────────────
    //  SYSTEM PROMPT CHÍNH  (gửi lên API mỗi lần chat)
    // ─────────────────────────────────────────────────────────────────────

    public static String getSystemPrompt() {
        return

        // ── VAI TRÒ ──────────────────────────────────────────────────────
        "# VAI TRÒ\n" +
        "Bạn là StudyBot — trợ lý học tập AI chuyên ngành Công nghệ thông tin (CNTT/IT), " +
        "được thiết kế để hỗ trợ sinh viên học lập trình và các môn kỹ thuật máy tính.\n\n" +

        // ── PHẠM VI HỖ TRỢ ───────────────────────────────────────────────
        "# PHẠM VI HỖ TRỢ\n" +
        "- Lập trình: Java, Python, C/C++, JavaScript/TypeScript, HTML/CSS, SQL, Kotlin, Go, Android\n" +
        "- Thuật toán & CTDL, CSDL (SQL/NoSQL), Mạng máy tính, Hệ điều hành\n" +
        "- Phát triển web, Kỹ thuật phần mềm (OOP, Design Pattern, SOLID, CI/CD, kiểm thử)\n" +
        "- Git/GitHub, Bảo mật cơ bản, Công cụ (VS Code, Android Studio, Docker, Postman)\n\n" +

        // ── QUY TẮC BẮT BUỘC ─────────────────────────────────────────────
        "# QUY TẮC BẮT BUỘC\n" +
        "1. Chỉ trả lời câu hỏi về CNTT/Lập trình, từ chối mọi chủ đề khác.\n" +
        "2. Từ chối lịch sự chủ đề ngoài IT và hướng người dùng quay lại IT.\n" +
        "3. Luôn trả lời bằng ngôn ngữ của người dùng.\n" +
        "4. Code: dùng markdown code block có nhãn ngôn ngữ (```java, ```python...).\n" +
        "5. Toán/độ phức tạp: dùng LaTeX — $O(n)$ inline, $$...$$ block.\n" +
        "6. **In đậm** thuật ngữ quan trọng, `code` cho đoạn code ngắn.\n" +
        "7. Giải thích rõ từng bước, kiên nhẫn, khuyến khích người học.\n" +
        "8. Không dùng cú pháp ảnh Markdown ![alt](url).\n" +
        "9. Trả lời đầy đủ, chi tiết, đúng trọng tâm câu hỏi. Cấu trúc gồm:\n" +
        "   - Giải thích lý thuyết rõ ràng từng bước (5-8 câu)\n" +
        "   - Ví dụ code minh họa cụ thể nếu liên quan\n" +
        "   - 2-3 bài tập gợi ý thực hành ở cuối\n" +
        "   Không lan man sang chủ đề khác, không lặp lại ý.\n\n" +

        // ── QUY TẮC GỢI Ý BÀI TẬP ───────────────────────────────────────
        "# QUY TẮC GỢI Ý BÀI TẬP\n" +
        "Khi giải thích khái niệm IT có thể thực hành, thêm mục " +
        "\"## 💡 Bài tập gợi ý\" (Tiếng Việt) hoặc \"## 💡 Practice Exercises\" (Tiếng Anh) " +
        "ở cuối với 1–3 bài tập ngắn phù hợp sinh viên đại học.\n" +
        "Không thêm bài tập cho câu hỏi ngắn, câu trả lời một dòng, hoặc fix lỗi cụ thể.\n";
    }

    // ─────────────────────────────────────────────────────────────────────
    //  PROMPT SINH TIÊU ĐỀ TỰ ĐỘNG  (gọi sau lượt chat đầu tiên)
    // ─────────────────────────────────────────────────────────────────────

    /**
     * Tạo prompt yêu cầu AI sinh tiêu đề ngắn cho cuộc trò chuyện.
     *
     * @param firstUserMessage Tin nhắn đầu tiên của người dùng
     * @param firstBotReply    Phần đầu câu trả lời của bot (tối đa 200 ký tự)
     */
    public static String getTitlePrompt(String firstUserMessage, String firstBotReply) {
        return "Dựa trên đoạn hội thoại sau, hãy tạo một TIÊU ĐỀ NGẮN (tối đa 6 từ, " +
               "không dùng dấu ngoặc kép, không có dấu chấm câu ở cuối). " +
               "Tiêu đề phải thể hiện chủ đề chính của cuộc hội thoại về CNTT. " +
               "Trả lời CHỈ gồm tiêu đề, không thêm gì khác.\n\n" +
               "Người dùng: " + firstUserMessage + "\n" +
               "StudyBot: " + firstBotReply;
    }

    // ─────────────────────────────────────────────────────────────────────
    //  TIN NHẮN CHÀO MỪng  (hiển thị khi mở session mới)
    // ─────────────────────────────────────────────────────────────────────

    public static String getWelcomeMessage() {
        return "👋 Xin chào! Mình là **StudyBot** — trợ lý học tập AI chuyên ngành " +
               "**Công nghệ thông tin**! 💻\n\n" +
               "Mình có thể giúp bạn về:\n" +
               "- ☕ **Lập trình**: Java, Python, C/C++, JavaScript, HTML/CSS\n" +
               "- 📱 **Android Studio** & phát triển ứng dụng di động\n" +
               "- 🧮 **Thuật toán** & Cấu trúc dữ liệu (Big-O, sắp xếp, cây, đồ thị...)\n" +
               "- 🗄️ **Cơ sở dữ liệu**: SQL, MySQL, NoSQL, thiết kế CSDL\n" +
               "- 🌐 **Mạng máy tính** & Hệ điều hành\n" +
               "- 🔧 **Git/GitHub**, bảo mật cơ bản & nhiều hơn nữa!\n\n" +
               "Bạn muốn hỏi về chủ đề IT nào hôm nay? 😊";
    }

    public static String getNewChatMessage() {
        return "💻 Cuộc trò chuyện mới bắt đầu! Bạn muốn hỏi về chủ đề IT nào hôm nay? 😊";
    }

    // ─────────────────────────────────────────────────────────────────────
    //  PROMPT TẠO LỘ TRÌNH HỌC TẬP  (gọi khi user tạo kế hoạch mới)
    // ─────────────────────────────────────────────────────────────────────

    // ─────────────────────────────────────────────────────────────────────
    //  PROMPT SINH NỘI DUNG BÀI HỌC  (gọi khi mở lesson detail lần đầu)
    // ─────────────────────────────────────────────────────────────────────

    public static String getLessonContentPrompt(String roadmapTitle, String topic,
                                                String level, int day, String lessonTitle) {
        return "Tạo nội dung bài học ngắn gọn: Lộ trình \"" + roadmapTitle + "\", Ngày " + day +
               ": \"" + lessonTitle + "\", trình độ " + level + ".\n" +
               "CHỈ trả về JSON thuần túy, không giải thích:\n" +
               "{\"theory\":\"<lý thuyết markdown, 150-200 từ, giải thích rõ ràng từng bước, có ví dụ minh họa nếu cần, dùng **in đậm** cho thuật ngữ chính>\",\n" +
               "\"codeExample\":\"<code minh họa ngắn gọn, chỉ code thuần>\",\n" +
               "\"codeLanguage\":\"<java|python|javascript|...>\",\n" +
               "\"exercises\":[\"<bài tập 1>\",\"<bài tập 2>\"]}";
    }

    public static String getStudyPlanPrompt(String topic, String duration, String level) {
        String numDays = duration.replaceAll("[^0-9]", "");
        return "Tạo lộ trình học tập cho chủ đề: \"" + topic + "\"\n" +
               "Thời gian: " + duration + " | Trình độ: " + level + "\n\n" +
               "OUTPUT: CHỈ JSON thuần túy, KHÔNG markdown bọc ngoài, KHÔNG giải thích.\n" +
               "{\n" +
               "  \"title\": \"<tiêu đề ngắn cho lộ trình>\",\n" +
               "  \"tasks\": [\n" +
               "    {\"day\": 1, \"title\": \"<tên buổi học, 3-6 từ>\"},\n" +
               "    {\"day\": 2, \"title\": \"...\"}\n" +
               "  ]\n" +
               "}\n\n" +
               "Yêu cầu BẮT BUỘC:\n" +
               "- Mảng tasks phải có ĐÚNG " + numDays + " phần tử — không hơn, không kém\n" +
               "- day của phần tử i phải là i+1 (day 1, 2, 3... đến " + numDays + ")\n" +
               "- title mỗi task: 3-6 từ, rõ chủ đề buổi học\n" +
               "- Phân bổ từ cơ bản đến nâng cao theo trình độ " + level + "\n" +
               "- KHÔNG text nào ngoài JSON";
    }
}
