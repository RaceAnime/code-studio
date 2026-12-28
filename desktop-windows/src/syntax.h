#pragma once
#include <windows.h>
#include <richedit.h>
#include <string>
#include <vector>
#include <algorithm>
#include "languages.h"

// Day Coder Obsidian-Cyan Dark Palette
namespace Theme {
    constexpr COLORREF BG_APP     = RGB(6, 16, 23);     // #061017
    constexpr COLORREF BG_BAR     = RGB(13, 28, 40);    // #0D1C28
    constexpr COLORREF BG_PANEL   = RGB(16, 34, 46);    // #10222E
    constexpr COLORREF BG_EDITOR  = RGB(9, 20, 29);     // #09141D
    constexpr COLORREF BG_GUTTER  = RGB(11, 24, 34);    // #0B1822
    constexpr COLORREF BG_TERM    = RGB(7, 19, 28);     // #07131C
    constexpr COLORREF BORDER     = RGB(28, 62, 78);    // subtle cyan border
    constexpr COLORREF ACCENT     = RGB(34, 211, 238);  // #22D3EE
    constexpr COLORREF ACCENT_DK  = RGB(4, 34, 43);     // #04222B
    constexpr COLORREF INK        = RGB(230, 244, 248); // #E6F4F8
    constexpr COLORREF MUTED      = RGB(126, 160, 174); // #7EA0AE
    constexpr COLORREF ERR_RED    = RGB(239, 68, 68);   // #EF4444
    constexpr COLORREF OK_GREEN   = RGB(16, 185, 129);  // #10B981

    // Syntax colors
    constexpr COLORREF SYN_KW     = RGB(56, 189, 248);  // #38BDF8
    constexpr COLORREF SYN_TYPE   = RGB(78, 201, 176);  // #4EC9B0
    constexpr COLORREF SYN_FN     = RGB(220, 220, 170); // #DCDCAA
    constexpr COLORREF SYN_STR    = RGB(134, 239, 172); // #86EFAC
    constexpr COLORREF SYN_CMT    = RGB(100, 116, 139); // #64748B
    constexpr COLORREF SYN_NUM    = RGB(251, 191, 36);  // #FBBF24
    constexpr COLORREF SYN_DIR    = RGB(192, 132, 252); // #C084FC
    constexpr COLORREF SYN_TAG    = RGB(251, 113, 133); // #FB7185
    constexpr COLORREF SYN_ATTR   = RGB(125, 211, 252); // #7DD3FC
    constexpr COLORREF SYN_OP     = RGB(148, 163, 184); // #94A3B8
}

inline std::wstring utf8ToWide(const std::string& s) {
    if (s.empty()) return L"";
    int n = MultiByteToWideChar(CP_UTF8, 0, s.data(), (int)s.size(), nullptr, 0);
    if (n <= 0) return L"";
    std::wstring w(n, L'\0');
    MultiByteToWideChar(CP_UTF8, 0, s.data(), (int)s.size(), &w[0], n);
    return w;
}

inline std::string wideToUtf8(const std::wstring& w) {
    if (w.empty()) return "";
    int n = WideCharToMultiByte(CP_UTF8, 0, w.data(), (int)w.size(), nullptr, 0, nullptr, nullptr);
    if (n <= 0) return "";
    std::string s(n, '\0');
    WideCharToMultiByte(CP_UTF8, 0, w.data(), (int)w.size(), &s[0], n, nullptr, nullptr);
    return s;
}

inline std::wstring normalizeCRLF(const std::wstring& in) {
    std::wstring out;
    out.reserve(in.size() + 32);
    for (size_t i = 0; i < in.size(); i++) {
        if (in[i] == L'\r') continue;
        out.push_back(in[i]);
    }
    return out;
}

inline std::wstring getRichEditText(HWND hEdit) {
    GETTEXTLENGTHEX tl = { GTL_NUMCHARS | GTL_DEFAULT, 1200 };
    LRESULT len = SendMessageW(hEdit, EM_GETTEXTLENGTHEX, (WPARAM)&tl, 0);
    if (len <= 0) return L"";
    std::wstring buf((size_t)len + 1, L'\0');
    GETTEXTEX gt = {};
    gt.cb = (DWORD)(buf.size() * sizeof(wchar_t));
    gt.flags = GT_DEFAULT;
    gt.codepage = 1200; // UTF-16LE
    SendMessageW(hEdit, EM_GETTEXTEX, (WPARAM)&gt, (LPARAM)&buf[0]);
    buf.resize(wcslen(buf.c_str()));
    return buf;
}

inline void setRichEditRangeColor(HWND hEdit, LONG start, LONG end, COLORREF color, bool bold = false, bool italic = false) {
    if (end <= start) return;
    SendMessageW(hEdit, EM_SETSEL, (WPARAM)start, (LPARAM)end);
    CHARFORMAT2W cf = {};
    cf.cbSize = sizeof(cf);
    cf.dwMask = CFM_COLOR | CFM_BOLD | CFM_ITALIC;
    cf.crTextColor = color;
    cf.dwEffects = (bold ? CFE_BOLD : 0) | (italic ? CFE_ITALIC : 0);
    SendMessageW(hEdit, EM_SETCHARFORMAT, SCF_SELECTION, (LPARAM)&cf);
}

inline void applySyntaxHighlight(HWND hEdit, const LanguageSpec& lang, bool& recoloringGuard) {
    if (recoloringGuard) return;
    recoloringGuard = true;

    DWORD oldMask = (DWORD)SendMessageW(hEdit, EM_GETEVENTMASK, 0, 0);
    SendMessageW(hEdit, EM_SETEVENTMASK, 0, 0);
    SendMessageW(hEdit, WM_SETREDRAW, FALSE, 0);

    CHARRANGE savedSel = {};
    SendMessageW(hEdit, EM_EXGETSEL, 0, (LPARAM)&savedSel);
    POINT savedScroll = {};
    SendMessageW(hEdit, EM_GETSCROLLPOS, 0, (LPARAM)&savedScroll);

    std::wstring text = getRichEditText(hEdit);
    LONG len = (LONG)text.size();

    // Base ink color for all text
    CHARFORMAT2W base = {};
    base.cbSize = sizeof(base);
    base.dwMask = CFM_COLOR | CFM_BOLD | CFM_ITALIC;
    base.crTextColor = Theme::INK;
    base.dwEffects = 0;
    SendMessageW(hEdit, EM_SETSEL, 0, -1);
    SendMessageW(hEdit, EM_SETCHARFORMAT, SCF_SELECTION, (LPARAM)&base);

    bool isSql = (lang.id == LangId::SQL);
    bool hashCmt = (lang.id == LangId::PYTHON || lang.id == LangId::BASH);
    bool slashCmt = (lang.id != LangId::PYTHON && lang.id != LangId::BASH &&
                     lang.id != LangId::SQL && lang.id != LangId::HTML && lang.id != LangId::JSON);
    bool isHtml = (lang.id == LangId::HTML);

    LONG i = 0;
    while (i < len) {
        wchar_t ch = text[i];
        // Note: RichEdit internal offsets match CR-delimited text from EM_GETTEXTEX(GT_DEFAULT)
        if ((hashCmt && ch == L'#') ||
            (slashCmt && ch == L'/' && i + 1 < len && text[i + 1] == L'/') ||
            (isSql && ch == L'-' && i + 1 < len && text[i + 1] == L'-')) {
            LONG s = i;
            while (i < len && text[i] != L'\r' && text[i] != L'\n') i++;
            setRichEditRangeColor(hEdit, s, i, Theme::SYN_CMT, false, true);
            continue;
        }
        if (slashCmt && ch == L'/' && i + 1 < len && text[i + 1] == L'*') {
            LONG s = i;
            i += 2;
            while (i + 1 < len && !(text[i] == L'*' && text[i + 1] == L'/')) i++;
            i = (i + 1 < len) ? i + 2 : len;
            setRichEditRangeColor(hEdit, s, i, Theme::SYN_CMT, false, true);
            continue;
        }
        if (isHtml && ch == L'<') {
            if (i + 3 < len && text[i+1] == L'!' && text[i+2] == L'-' && text[i+3] == L'-') {
                LONG s = i; i += 4;
                while (i + 2 < len && !(text[i] == L'-' && text[i+1] == L'-' && text[i+2] == L'>')) i++;
                i = (i + 2 < len) ? i + 3 : len;
                setRichEditRangeColor(hEdit, s, i, Theme::SYN_CMT, false, true);
                continue;
            }
            LONG s = i++;
            if (i < len && text[i] == L'/') i++;
            while (i < len && (iswalnum(text[i]) || text[i] == L'-' || text[i] == L'!')) i++;
            setRichEditRangeColor(hEdit, s, i, Theme::SYN_TAG, true);
            while (i < len && text[i] != L'>') {
                if (text[i] == L'"' || text[i] == L'\'') {
                    wchar_t q = text[i]; LONG vs = i++;
                    while (i < len && text[i] != q) i++;
                    if (i < len) i++;
                    setRichEditRangeColor(hEdit, vs, i, Theme::SYN_STR);
                } else if (iswalpha(text[i]) || text[i] == L'-' || text[i] == L':') {
                    LONG as = i;
                    while (i < len && (iswalnum(text[i]) || text[i] == L'-' || text[i] == L':' || text[i] == L'_')) i++;
                    setRichEditRangeColor(hEdit, as, i, Theme::SYN_ATTR);
                } else i++;
            }
            if (i < len && text[i] == L'>') {
                setRichEditRangeColor(hEdit, i, i + 1, Theme::SYN_TAG);
                i++;
            }
            continue;
        }
        if ((lang.id == LangId::C || lang.id == LangId::CPP) && ch == L'#') {
            LONG s = i++;
            while (i < len && (iswalnum(text[i]) || text[i] == L'_')) i++;
            std::wstring dir = text.substr(s, i - s);
            setRichEditRangeColor(hEdit, s, i, Theme::SYN_DIR, true);
            if (dir == L"#include") {
                while (i < len && (text[i] == L' ' || text[i] == L'\t')) i++;
                if (i < len && (text[i] == L'<' || text[i] == L'"')) {
                    wchar_t cl = (text[i] == L'<') ? L'>' : L'"';
                    LONG hs = i++;
                    while (i < len && text[i] != cl && text[i] != L'\r' && text[i] != L'\n') i++;
                    if (i < len && text[i] == cl) i++;
                    setRichEditRangeColor(hEdit, hs, i, Theme::SYN_STR);
                }
            }
            continue;
        }
        if (ch == L'@' && (lang.id == LangId::PYTHON || lang.id == LangId::JAVA || lang.id == LangId::TYPESCRIPT)) {
            LONG s = i++;
            while (i < len && (iswalnum(text[i]) || text[i] == L'_' || text[i] == L'.')) i++;
            setRichEditRangeColor(hEdit, s, i, Theme::SYN_DIR);
            continue;
        }
        if (lang.id == LangId::PYTHON && i + 2 < len &&
            ((ch == L'"' && text[i+1] == L'"' && text[i+2] == L'"') ||
             (ch == L'\'' && text[i+1] == L'\'' && text[i+2] == L'\''))) {
            wchar_t q = ch; LONG s = i; i += 3;
            while (i + 2 < len && !(text[i] == q && text[i+1] == q && text[i+2] == q)) i++;
            i = (i + 2 < len) ? i + 3 : len;
            setRichEditRangeColor(hEdit, s, i, Theme::SYN_STR);
            continue;
        }
        if (ch == L'"' || ch == L'\'' || ((lang.id == LangId::JAVASCRIPT || lang.id == LangId::TYPESCRIPT) && ch == L'`')) {
            wchar_t q = ch; LONG s = i++;
            bool multi = (q == L'`');
            while (i < len && text[i] != q && (multi || (text[i] != L'\r' && text[i] != L'\n'))) {
                if (text[i] == L'\\' && i + 1 < len) i += 2;
                else i++;
            }
            if (i < len && text[i] == q) i++;
            setRichEditRangeColor(hEdit, s, i, Theme::SYN_STR);
            continue;
        }
        if (iswdigit(ch) && (i == 0 || (!iswalnum(text[i - 1]) && text[i - 1] != L'_'))) {
            LONG s = i++;
            while (i < len && (iswalnum(text[i]) || text[i] == L'.' || text[i] == L'_')) i++;
            setRichEditRangeColor(hEdit, s, i, Theme::SYN_NUM);
            continue;
        }
        if (iswalpha(ch) || ch == L'_') {
            LONG s = i++;
            while (i < len && (iswalnum(text[i]) || text[i] == L'_')) i++;
            std::wstring ww = text.substr(s, i - s);
            std::string w = wideToUtf8(ww);
            bool rustMacro = (lang.id == LangId::RUST && i < len && text[i] == L'!');
            if (rustMacro) i++;
            LONG j = i;
            while (j < len && text[j] == L' ') j++;
            bool isCall = (j < len && text[j] == L'(');
            if (wordInList(lang.keywords, w, isSql)) {
                setRichEditRangeColor(hEdit, s, i, Theme::SYN_KW, true);
            } else if (wordInList(lang.types, w, isSql)) {
                setRichEditRangeColor(hEdit, s, i, Theme::SYN_TYPE);
            } else if (isCall || rustMacro) {
                setRichEditRangeColor(hEdit, s, i, Theme::SYN_FN);
            }
            continue;
        }
        if (wcschr(L"=+-*/%&|^!<>?:", ch)) {
            setRichEditRangeColor(hEdit, i, i + 1, Theme::SYN_OP);
        }
        i++;
    }

    SendMessageW(hEdit, EM_EXSETSEL, 0, (LPARAM)&savedSel);
    SendMessageW(hEdit, EM_SETSCROLLPOS, 0, (LPARAM)&savedScroll);
    SendMessageW(hEdit, WM_SETREDRAW, TRUE, 0);
    InvalidateRect(hEdit, nullptr, FALSE);
    SendMessageW(hEdit, EM_SETEVENTMASK, 0, oldMask);
    recoloringGuard = false;
}

inline std::wstring formatCodeBrace(const std::wstring& raw, const LanguageSpec& lang) {
    if (lang.id == LangId::PYTHON || lang.id == LangId::SQL || lang.id == LangId::BASH) {
        std::wstring out;
        std::wstring line;
        for (size_t i = 0; i <= raw.size(); i++) {
            wchar_t c = (i < raw.size()) ? raw[i] : L'\n';
            if (c == L'\r') continue;
            if (c == L'\n') {
                while (!line.empty() && (line.back() == L' ' || line.back() == L'\t')) line.pop_back();
                out += line;
                if (i < raw.size()) out += L"\r\n";
                line.clear();
            } else if (c == L'\t') {
                line += L"    ";
            } else {
                line.push_back(c);
            }
        }
        return out;
    }

    std::wstring out;
    int level = 0;
    bool inBlockCmt = false;
    std::wstring cur;
    std::vector<std::wstring> lines;
    for (wchar_t c : raw) {
        if (c == L'\r') continue;
        if (c == L'\n') { lines.push_back(cur); cur.clear(); }
        else cur.push_back(c);
    }
    lines.push_back(cur);

    for (size_t li = 0; li < lines.size(); li++) {
        std::wstring line = lines[li];
        size_t a = line.find_first_not_of(L" \t");
        if (a == std::wstring::npos) {
            if (li + 1 < lines.size()) out += L"\r\n";
            continue;
        }
        size_t b = line.find_last_not_of(L" \t");
        line = line.substr(a, b - a + 1);

        if ((lang.id == LangId::C || lang.id == LangId::CPP) && line[0] == L'#') {
            out += line;
            if (li + 1 < lines.size()) out += L"\r\n";
            continue;
        }
        if (lang.id == LangId::HTML) {
            bool isClose = (line.size() >= 2 && line[0] == L'<' && line[1] == L'/');
            if (isClose && level > 0) level--;
            out.append(level * 4, L' ');
            out += line;
            if (li + 1 < lines.size()) out += L"\r\n";
            if (!isClose && line[0] == L'<' && line.find(L"</") == std::wstring::npos &&
                line.find(L"/>") == std::wstring::npos && line.find(L"<!--") != 0 && line.find(L"<!") != 0) {
                if (line.find(L"<meta") != 0 && line.find(L"<br") != 0 && line.find(L"<hr") != 0 &&
                    line.find(L"<img") != 0 && line.find(L"<input") != 0 && line.find(L"<link") != 0) {
                    level++;
                }
            }
            continue;
        }

        int leadingClose = 0;
        while (leadingClose < (int)line.size() && (line[leadingClose] == L'}' || line[leadingClose] == L')' || line[leadingClose] == L']'))
            leadingClose++;
        int eff = std::max(0, level - leadingClose);
        if (line.rfind(L"case ", 0) == 0 || line.rfind(L"default:", 0) == 0) eff = std::max(0, eff - 1);
        out.append(eff * 4, L' ');
        out += line;
        if (li + 1 < lines.size()) out += L"\r\n";

        for (size_t i = 0; i < line.size(); i++) {
            wchar_t c = line[i];
            if (inBlockCmt) {
                if (c == L'*' && i + 1 < line.size() && line[i + 1] == L'/') { inBlockCmt = false; i++; }
                continue;
            }
            if (c == L'/' && i + 1 < line.size() && line[i + 1] == L'/') break;
            if (c == L'/' && i + 1 < line.size() && line[i + 1] == L'*') { inBlockCmt = true; i++; continue; }
            if (c == L'"' || c == L'\'' || c == L'`') {
                wchar_t q = c; i++;
                while (i < line.size() && line[i] != q) {
                    if (line[i] == L'\\' && i + 1 < line.size()) i += 2; else i++;
                }
                continue;
            }
            if (c == L'{') level++;
            else if (c == L'}') level = std::max(0, level - 1);
        }
    }
    return out;
}
