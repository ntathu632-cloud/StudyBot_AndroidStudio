package com.example.studybot.adapter;

import com.example.studybot.R;
import com.example.studybot.model.ChatMessage;

import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MathChatAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    private static final int VIEW_USER   = 0;
    private static final int VIEW_BOT    = 1;
    private static final int VIEW_TYPING = 2;

    private final List<ChatMessage> messages;
    private final Context           context;
    private final boolean           isDark;
    private final Handler           handler = new Handler(Looper.getMainLooper());

    // track vị trí scroll để tránh giật khi stream
    private RecyclerView attachedRecycler;
    private boolean      userIsAtBottom = true;

    public interface OnRegenerateListener {
        void onRegenerate(int botMessageIndex);
    }
    private OnRegenerateListener regenerateListener;
    public void setOnRegenerateListener(OnRegenerateListener l) { this.regenerateListener = l; }

    public interface OnReplyListener {
        void onReply(String prefillText);
    }
    private OnReplyListener replyListener;
    public void setOnReplyListener(OnReplyListener l) { this.replyListener = l; }

    public MathChatAdapter(Context ctx, List<ChatMessage> messages, boolean isDark) {
        this.context  = ctx;
        this.messages = messages;
        this.isDark   = isDark;
    }

    // ── Fix 3: gắn scroll listener khi attach vào RecyclerView ──
    @Override
    public void onAttachedToRecyclerView(@NonNull RecyclerView rv) {
        super.onAttachedToRecyclerView(rv);
        attachedRecycler = rv;
        rv.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override public void onScrolled(@NonNull RecyclerView r, int dx, int dy) {
                LinearLayoutManager lm = (LinearLayoutManager) r.getLayoutManager();
                if (lm == null) return;
                int last  = lm.findLastVisibleItemPosition();
                int total = getItemCount() - 1;
                userIsAtBottom = (last >= total - 1);
            }
        });
    }

    @Override
    public void onDetachedFromRecyclerView(@NonNull RecyclerView rv) {
        super.onDetachedFromRecyclerView(rv);
        attachedRecycler = null;
    }

    /**
     * Fix 3: Gọi từ MainActivity thay cho smoothScrollToPosition trực tiếp.
     * Chỉ scroll nếu user đang ở cuối — không giật khi user cuộn lên đọc.
     */
    public void smartScrollToBottom() {
        if (attachedRecycler == null || !userIsAtBottom) return;
        int last = getItemCount() - 1;
        if (last >= 0) attachedRecycler.smoothScrollToPosition(last);
    }

    // Cập nhật tin nhắn bot qua JS eval — không reload WebView, không giật
    public void updateStreamingMessage(int pos, String text) {
        if (pos < 0 || pos >= messages.size()) return;
        messages.get(pos).setText(text);
        if (attachedRecycler == null) return;
        RecyclerView.ViewHolder vh = attachedRecycler.findViewHolderForAdapterPosition(pos);
        if (vh instanceof BotVH) {
            ((BotVH) vh).streamUpdate(text);
        }
    }

    // Render hoàn chỉnh (có KaTeX) + cập nhật nút regenerate sau khi stream xong
    public void finalizeStreamingMessage(int pos, String text) {
        if (pos < 0 || pos >= messages.size()) return;
        messages.get(pos).setText(text);
        if (attachedRecycler != null) {
            RecyclerView.ViewHolder vh = attachedRecycler.findViewHolderForAdapterPosition(pos);
            if (vh instanceof BotVH) {
                ((BotVH) vh).finalizeRender(text);
            }
        }
        notifyItemChanged(pos);
    }

    // ─────────────────────────────────────────────

    @Override public int getItemViewType(int pos) {
        int t = messages.get(pos).getType();
        if (t == ChatMessage.TYPE_USER)   return VIEW_USER;
        if (t == ChatMessage.TYPE_TYPING) return VIEW_TYPING;
        return VIEW_BOT;
    }

    @NonNull @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inf = LayoutInflater.from(context);
        if (viewType == VIEW_USER)
            return new UserVH(inf.inflate(R.layout.item_message_user, parent, false));
        if (viewType == VIEW_TYPING)
            return new TypingVH(inf.inflate(R.layout.item_typing, parent, false));
        return new BotVH(inf.inflate(R.layout.item_message_bot, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int pos) {
        ChatMessage msg  = messages.get(pos);
        String      time = new SimpleDateFormat("HH:mm", Locale.getDefault())
                .format(new Date(msg.getTimestamp()));

        if (holder instanceof UserVH) {
            UserVH h = (UserVH) holder;
            h.tvTime.setText(time);

            // Image attachment
            android.graphics.Bitmap bmp = msg.getImageBitmap();
            if (bmp != null) {
                h.cardUserImage.setVisibility(View.VISIBLE);
                h.ivUserImage.setImageBitmap(bmp);
            } else {
                h.cardUserImage.setVisibility(View.GONE);
            }

            // Text bubble — hide when image-only message
            if (!msg.getText().isEmpty()) {
                h.cardUserText.setVisibility(View.VISIBLE);
                h.tvMessage.setText(msg.getText());
            } else {
                h.cardUserText.setVisibility(View.GONE);
            }

            View.OnLongClickListener userLongPress = v -> {
                if (!msg.getText().isEmpty()) copyToClipboard(msg.getText());
                return true;
            };
            h.tvMessage.setOnLongClickListener(userLongPress);
            h.itemView.setOnLongClickListener(userLongPress);

        } else if (holder instanceof BotVH) {
            BotVH h = (BotVH) holder;
            h.tvTime.setText(time);
            h.isWebViewReady = false;

            h.webView.stopLoading();
            h.webView.loadUrl("about:blank");

            loadMathContent(h.webView, msg.getText(), () -> h.isWebViewReady = true);

            // Long-press vẫn copy nhanh (không mở menu)
            View.OnLongClickListener botLongPress = v -> {
                copyToClipboard(msg.getText());
                return true;
            };
            h.webView.setOnLongClickListener(botLongPress);
            h.itemView.setOnLongClickListener(botLongPress);

            // Nút copy luôn hiển thị dưới tin nhắn bot
            h.btnCopy.setOnClickListener(v -> copyToClipboard(msg.getText()));

            // Nút thử lại: chỉ hiện khi tin nhắn là lỗi kết nối
            if (isErrorMessage(msg.getText())) {
                h.btnRetry.setVisibility(View.VISIBLE);
                h.btnRetry.setOnClickListener(v -> {
                    int p = h.getAdapterPosition();
                    if (p != RecyclerView.NO_POSITION && regenerateListener != null)
                        regenerateListener.onRegenerate(p);
                });
            } else {
                h.btnRetry.setVisibility(View.GONE);
                h.btnRetry.setOnClickListener(null);
            }

        } else if (holder instanceof TypingVH) {
            ((TypingVH) holder).startAnimation();
        }
    }

    // ── Fix 2: clear WebView khi ViewHolder bị recycle ──
    @Override
    public void onViewRecycled(@NonNull RecyclerView.ViewHolder h) {
        super.onViewRecycled(h);
        if (h instanceof TypingVH) {
            ((TypingVH) h).stopAnimation();
        } else if (h instanceof BotVH) {
            BotVH botVH = (BotVH) h;
            botVH.isWebViewReady = false;
            botVH.webView.stopLoading();
            botVH.webView.loadUrl("about:blank");
            ViewGroup.LayoutParams lp = botVH.webView.getLayoutParams();
            if (lp != null) {
                lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                botVH.webView.setLayoutParams(lp);
            }
        }
    }

    @Override public int getItemCount() { return messages.size(); }

    // ─────────────────────────────────────────────
    //  Clipboard + text helpers
    // ─────────────────────────────────────────────

    private boolean isErrorMessage(String text) {
        return text != null && text.startsWith("Không thể kết nối tới máy chủ");
    }

    private String cleanForText(String text) {
        return text
                .replaceAll("\\*\\*(.+?)\\*\\*", "$1")
                .replaceAll("\\*(.+?)\\*", "$1")
                .replaceAll("`{3}[\\w]*\\n?", "")
                .replaceAll("`(.+?)`", "$1")
                .replaceAll("#{1,6}\\s", "")
                .trim();
    }

    private void copyToClipboard(String text) {
        ClipboardManager cb =
                (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        cb.setPrimaryClip(ClipData.newPlainText("StudyBot", cleanForText(text)));
        Toast.makeText(context, "Đã sao chép", Toast.LENGTH_SHORT).show();
    }

    // ─────────────────────────────────────────────
    //  JavascriptInterface — WebView báo chiều cao
    // ─────────────────────────────────────────────

    class HeightBridge {
        private final WebView webView;
        private final float   density;

        HeightBridge(WebView wv) {
            this.webView = wv;
            this.density = context.getResources().getDisplayMetrics().density;
        }

        @JavascriptInterface
        public void reportHeight(int heightPx) {
            int heightDevice = (int) (heightPx * density + 0.5f);
            handler.post(() -> {
                ViewGroup.LayoutParams lp = webView.getLayoutParams();
                if (lp != null && lp.height != heightDevice) {
                    lp.height = heightDevice;
                    webView.setLayoutParams(lp);
                    webView.requestLayout();
                }
            });
        }

        @JavascriptInterface
        public void copyCode(String code) {
            handler.post(() -> {
                ClipboardManager cb =
                        (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
                cb.setPrimaryClip(ClipData.newPlainText("code", code));
                Toast.makeText(context, "Đã sao chép code", Toast.LENGTH_SHORT).show();
            });
        }
    }

    // ─────────────────────────────────────────────
    //  WebView render KaTeX + Markdown
    // ─────────────────────────────────────────────

    @SuppressLint("SetJavaScriptEnabled")
    private void loadMathContent(WebView webView, String rawText, Runnable onReady) {
        WebSettings ws = webView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setCacheMode(WebSettings.LOAD_CACHE_ELSE_NETWORK);
        // Fix 1: tắt zoom gesture để không trigger text selection
        ws.setSupportZoom(false);
        ws.setBuiltInZoomControls(false);
        ws.setDisplayZoomControls(false);
        webView.setBackgroundColor(Color.TRANSPARENT);
        webView.addJavascriptInterface(new HeightBridge(webView), "Android");

        // Reset height trước khi load
        ViewGroup.LayoutParams lp = webView.getLayoutParams();
        if (lp != null) {
            lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            webView.setLayoutParams(lp);
        }

        webView.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView view, String url) {
                if ("about:blank".equals(url)) return;
                if (onReady != null) onReady.run();
                handler.postDelayed(() ->
                        view.evaluateJavascript(
                                "Android.reportHeight(document.body.scrollHeight);", null), 200);
            }
        });

        // Design system palette — synced with colors.xml
        String fg         = isDark ? "#F5F1F1" : "#1E1E1E";     // color_dark_text / color_text_primary
        String accentC    = isDark ? "#D96C47" : "#D96C47";    // soft accent — same warm orange both modes
        String borderC    = isDark ? "#3A3030" : "#E8DADA";    // color_dark_outline_variant / color_outline_variant
        String thBg       = isDark ? "#231F1F" : "#F5EAEA";    // table header bg (card surface)
        // Inline code: warm tones
        String inlineBg       = isDark ? "#2B2525" : "#F5EAEA";
        String inlineFg       = isDark ? "#D96C47" : "#6E0B05";
        // Code block: warm dark bg
        String preBg          = isDark ? "#181515" : "#F5F5F5";
        String preFg          = isDark ? "#E8E0E0" : "#252525";
        String preBorderC     = isDark ? "#3A3030" : "#E0E0E0";
        // Code block header bar
        String codeHeaderBg   = isDark ? "#1A1717" : "#EBEBEB";
        String codeHeaderBord = isDark ? "#2C2828" : "#D5D5D5";
        String codeLangFg     = isDark ? "#918585" : "#888888";
        String codeCopyBg     = isDark ? "#2A2626" : "#D5D5D5";
        String codeCopyFg     = isDark ? "#A09898" : "#505050";

        String escaped = rawText
                .replace("\\", "\\\\")
                .replace("`", "\\`")
                .replace("$", "\\$")
                .replace("</", "<\\/");

        String html =
                "<!DOCTYPE html><html><head>" +
                        "<meta name='viewport' content='width=device-width,initial-scale=1," +
                        "maximum-scale=1,user-scalable=no'>" +
                        "<link rel='stylesheet' href='https://cdn.jsdelivr.net/npm/katex@0.16.9/dist/katex.min.css'>" +
                        "<script src='https://cdn.jsdelivr.net/npm/katex@0.16.9/dist/katex.min.js'></script>" +
                        "<script src='https://cdn.jsdelivr.net/npm/katex@0.16.9/dist/contrib/auto-render.min.js'></script>" +
                        "<script src='https://cdn.jsdelivr.net/npm/marked@9.1.6/marked.min.js'></script>" +
                        "<style>" +
                        "*{margin:0;padding:0;box-sizing:border-box}" +
                        "*{-webkit-user-select:none!important;user-select:none!important}" +
                        "html,body{width:100%;max-width:100%;overflow-x:hidden;direction:ltr}" +
                        "body{background:transparent;color:" + fg + ";" +
                        "     font-family:'Roboto','Noto Sans','Inter',system-ui,sans-serif;" +
                        "     font-size:16px;line-height:1.8;padding:4px 4px 8px 4px;" +
                        "     word-wrap:break-word;overflow-wrap:break-word;" +
                        "     text-align:left}" +
                        "strong{font-weight:700;color:" + (isDark ? "#F5D5D5" : "#4A0000") + "}" +
                        "em{font-style:italic;opacity:0.9}" +
                        // Headings — accent color, clear hierarchy
                        "h1,h2,h3,h4{color:" + accentC + ";line-height:1.35;font-weight:700}" +
                        "h1{font-size:1.2em;margin:14px 0 6px}" +
                        "h2{font-size:1.1em;margin:12px 0 5px;padding-bottom:4px;" +
                        "   border-bottom:1px solid " + borderC + "}" +
                        "h3{font-size:1.02em;margin:10px 0 4px}" +
                        "h4{font-size:0.97em;margin:8px 0 3px}" +
                        "p{margin:0 0 12px 0}p:last-child{margin-bottom:4px}" +
                        // Inline code — sans-serif để hiển thị tiếng Việt đúng
                        "code{background:" + inlineBg + ";color:" + inlineFg + ";" +
                        "     padding:2px 6px;border-radius:5px;" +
                        "     font-family:'Roboto','Noto Sans',system-ui,sans-serif;" +
                        "     font-size:0.87em;word-break:break-word;font-weight:500}" +
                        // Code block: pre reset, .code-block wrapper xử lý layout
                        "pre{margin:0;padding:12px 14px;background:transparent;" +
                        "    white-space:pre;display:block;width:100%;box-sizing:border-box;" +
                        "    text-align:left}" +
                        "pre code{background:transparent;padding:0;border-radius:0;" +
                        "         font-family:'Roboto','Noto Sans',system-ui,sans-serif;" +
                        "         font-size:14px;color:" + preFg + ";" +
                        "         white-space:pre;display:block;min-width:100%;" +
                        "         line-height:1.65;font-weight:400;" +
                        "         word-break:normal;overflow-wrap:normal;text-align:left}" +
                        // Code block container — full-width card style
                        ".code-block{background:" + preBg + ";border-radius:14px;" +
                        "            margin:10px 0;overflow:hidden;" +
                        "            border:1px solid " + preBorderC + ";" +
                        "            width:100%;box-sizing:border-box;display:block}" +
                        // Header: language label + copy button
                        ".code-header{display:flex;align-items:center;" +
                        "             justify-content:space-between;padding:7px 12px;" +
                        "             background:" + codeHeaderBg + ";" +
                        "             border-bottom:1px solid " + codeHeaderBord + ";" +
                        "             width:100%;box-sizing:border-box}"  +
                        ".lang-label{font-size:11.5px;color:" + codeLangFg + ";" +
                        "            text-transform:lowercase;" +
                        "            font-family:'Roboto',system-ui,sans-serif;letter-spacing:0.3px}" +
                        ".copy-btn{background:" + codeCopyBg + ";color:" + codeCopyFg + ";" +
                        "          border:none;border-radius:7px;padding:4px 10px;" +
                        "          font-size:11.5px;font-family:'Roboto',system-ui,sans-serif;" +
                        "          cursor:pointer;-webkit-tap-highlight-color:transparent;" +
                        "          line-height:1.4}" +
                        ".copy-btn:active{opacity:0.6}" +
                        // Scroll wrapper — chỉ code block scroll ngang, không vỡ layout chat
                        ".code-scroll{width:100%;overflow-x:auto;display:block;" +
                        "             -webkit-overflow-scrolling:touch}" +
                        // Lists
                        "ul,ol{padding-left:24px;margin:6px 0 12px 0}" +
                        "li{margin:5px 0;line-height:1.7}" +
                        // Blockquote
                        "blockquote{border-left:3px solid " + accentC + ";" +
                        "           padding:6px 14px;margin:10px 0;" +
                        "           background:" + (isDark ? "rgba(232,137,122,0.08)" : "rgba(217,108,71,0.07)") + ";" +
                        "           border-radius:0 8px 8px 0;font-style:italic;opacity:0.9}" +
                        // Table wrap
                        ".table-wrap{width:100%;overflow-x:auto;margin:12px 0;" +
                        "            -webkit-overflow-scrolling:touch;border-radius:10px;" +
                        "            border:1px solid " + borderC + "}" +
                        "table{border-collapse:collapse;min-width:100%;font-size:0.9em}" +
                        "th,td{border:1px solid " + borderC + ";padding:8px 12px;" +
                        "      text-align:left;white-space:nowrap}" +
                        "th{background:" + thBg + ";font-weight:600;color:" + accentC + "}" +
                        "tr:nth-child(even){background:rgba(128,128,128,0.04)}" +
                        // HR
                        "hr{border:none;border-top:1px solid " + borderC + ";margin:12px 0}" +
                        // LaTeX
                        ".katex{font-size:1.06em}" +
                        ".katex-display{overflow-x:auto;overflow-y:hidden;" +
                        "               margin:12px 0;padding:6px 0;max-width:100%;" +
                        "               -webkit-overflow-scrolling:touch}" +
                        // Links
                        "a{color:" + accentC + ";text-decoration:none;word-break:break-all}" +
                        "img{max-width:100%;height:auto;border-radius:8px}" +
                        "</style></head><body>" +
                        "<div id='root'></div>" +
                        "<script>" +
                        // Lưu code content theo index để copy button truy cập an toàn
                        "window._codes=[];" +
                        "function copyCode(i){" +
                        "  if(window.Android&&window._codes[i]!=null)" +
                        "    window.Android.copyCode(window._codes[i]);" +
                        "}" +
                        "const r=new marked.Renderer();" +
                        "r.table=function(h,b){" +
                        "  return '<div class=\"table-wrap\"><table><thead>'+h+'</thead><tbody>'+b+'</tbody></table></div>';" +
                        "};" +
                        // Custom code block: header (language + copy btn) + scroll wrapper
                        "r.code=function(code,lang){" +
                        "  var i=window._codes.length;" +
                        "  window._codes.push(code||'');" +
                        "  var l=(lang||'').split(/\\s+/)[0];" +
                        "  var e=(code||'').replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;');" +
                        "  return '<div class=\"code-block\">'+" +
                        "         '<div class=\"code-header\">'+" +
                        "         '<span class=\"lang-label\">'+l+'</span>'+" +
                        "         '<button class=\"copy-btn\" onclick=\"copyCode('+i+')\">Sao chép</button>'+" +
                        "         '</div>'+" +
                        "         '<div class=\"code-scroll\"><pre><code>'+e+'</code></pre></div>'+" +
                        "         '</div>';" +
                        "};" +
                        "marked.use({renderer:r});" +
                        "document.getElementById('root').innerHTML=marked.parse(`" + escaped + "`);" +
                        "renderMathInElement(document.body,{" +
                        "  delimiters:[" +
                        "    {left:'$$',right:'$$',display:true}," +
                        "    {left:'$',right:'$',display:false}," +
                        "    {left:'\\\\[',right:'\\\\]',display:true}," +
                        "    {left:'\\\\(',right:'\\\\)',display:false}" +
                        "  ],throwOnError:false,output:'html'" +
                        "});" +
                        "Android.reportHeight(document.body.scrollHeight);" +
                        "</script></body></html>";

        webView.loadDataWithBaseURL(
                "https://cdn.jsdelivr.net", html, "text/html", "UTF-8", null);
    }

    // ─────────────────────────────────────────────
    //  ViewHolders
    // ─────────────────────────────────────────────

    static class UserVH extends RecyclerView.ViewHolder {
        TextView  tvMessage, tvTime;
        View      cardUserText, cardUserImage;
        android.widget.ImageView ivUserImage;
        UserVH(View v) {
            super(v);
            tvMessage     = v.findViewById(R.id.tvMessage);
            tvTime        = v.findViewById(R.id.tvTime);
            cardUserText  = v.findViewById(R.id.cardUserText);
            cardUserImage = v.findViewById(R.id.cardUserImage);
            ivUserImage   = v.findViewById(R.id.ivUserImage);
        }
    }

    static class BotVH extends RecyclerView.ViewHolder {
        WebView   webView;
        TextView  tvTime;
        ImageView btnCopy;
        TextView  btnRetry;
        boolean   isWebViewReady = false;

        BotVH(View v) {
            super(v);
            webView  = v.findViewById(R.id.webViewMessage);
            tvTime   = v.findViewById(R.id.tvTime);
            btnCopy  = v.findViewById(R.id.btnCopy);
            btnRetry = v.findViewById(R.id.btnRetry);
        }

        // Cập nhật nội dung qua JS (không reload page) — dùng khi đang stream
        void streamUpdate(String rawText) {
            if (!isWebViewReady) return;
            String esc = rawText
                    .replace("\\", "\\\\")
                    .replace("`", "\\`")
                    .replace("$", "\\$")
                    .replace("</", "<\\/");
            webView.evaluateJavascript(
                    "(function(){try{" +
                    "window._codes=[];" +
                    "var r=document.getElementById('root');" +
                    "if(r&&window.marked)r.innerHTML=window.marked.parse(`" + esc + "`);" +
                    "if(window.Android)window.Android.reportHeight(document.body.scrollHeight);" +
                    "}catch(e){}})();", null);
        }

        // Render đầy đủ Markdown + KaTeX — gọi khi stream xong
        void finalizeRender(String rawText) {
            if (!isWebViewReady) return;
            String esc = rawText
                    .replace("\\", "\\\\")
                    .replace("`", "\\`")
                    .replace("$", "\\$")
                    .replace("</", "<\\/");
            webView.evaluateJavascript(
                    "(function(){try{" +
                    "window._codes=[];" +
                    "var r=document.getElementById('root');" +
                    "if(r&&window.marked)r.innerHTML=window.marked.parse(`" + esc + "`);" +
                    "if(window.renderMathInElement)renderMathInElement(document.body,{" +
                    "delimiters:[{left:'$$',right:'$$',display:true}," +
                    "{left:'$',right:'$',display:false}," +
                    "{left:'\\\\\\\\[',right:'\\\\\\\\]',display:true}," +
                    "{left:'\\\\\\\\(',right:'\\\\\\\\)',display:false}]," +
                    "throwOnError:false,output:'html'});" +
                    "if(window.Android)window.Android.reportHeight(document.body.scrollHeight);" +
                    "}catch(e){}})();", null);
        }
    }

    static class TypingVH extends RecyclerView.ViewHolder {
        final View dot1, dot2, dot3;
        final ObjectAnimator[] animators = new ObjectAnimator[3];

        TypingVH(View v) {
            super(v);
            dot1 = v.findViewById(R.id.dot1);
            dot2 = v.findViewById(R.id.dot2);
            dot3 = v.findViewById(R.id.dot3);
        }

        void startAnimation() {
            stopAnimation();
            animators[0] = pulse(dot1, 0);
            animators[1] = pulse(dot2, 160);
            animators[2] = pulse(dot3, 320);
            for (ObjectAnimator a : animators) a.start();
        }

        void stopAnimation() {
            for (int i = 0; i < animators.length; i++) {
                if (animators[i] != null) {
                    animators[i].cancel();
                    animators[i] = null;
                }
            }
            resetDot(dot1);
            resetDot(dot2);
            resetDot(dot3);
        }

        private static void resetDot(View v) {
            if (v == null) return;
            v.setAlpha(0.35f);
            v.setScaleX(0.75f);
            v.setScaleY(0.75f);
        }

        private static ObjectAnimator pulse(View v, int delayMs) {
            PropertyValuesHolder alpha  = PropertyValuesHolder.ofFloat("alpha",  0.3f, 1.0f);
            PropertyValuesHolder scaleX = PropertyValuesHolder.ofFloat("scaleX", 0.65f, 1.0f);
            PropertyValuesHolder scaleY = PropertyValuesHolder.ofFloat("scaleY", 0.65f, 1.0f);
            ObjectAnimator anim = ObjectAnimator.ofPropertyValuesHolder(v, alpha, scaleX, scaleY);
            anim.setDuration(480);
            anim.setStartDelay(delayMs);
            anim.setRepeatCount(ValueAnimator.INFINITE);
            anim.setRepeatMode(ValueAnimator.REVERSE);
            anim.setInterpolator(new AccelerateDecelerateInterpolator());
            return anim;
        }
    }
}