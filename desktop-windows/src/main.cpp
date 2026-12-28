#ifndef UNICODE
#define UNICODE
#endif
#ifndef _UNICODE
#define _UNICODE
#endif
#define WIN32_LEAN_AND_MEAN
#include <windows.h>
#include <commctrl.h>
#include <commdlg.h>
#include <dwmapi.h>
#include <richedit.h>
#include <shellapi.h>
#include <string>
#include <vector>
#include <thread>
#include <memory>
#include <algorithm>
#include <cstdio>
#include "languages.h"
#include "syntax.h"
#include "runner.h"

#pragma comment(lib, "comctl32.lib")

// Control IDs
enum CtrlId {
    ID_BTN_RUN = 1001,
    ID_BTN_NEW,
    ID_BTN_OPEN,
    ID_BTN_SAVE,
    ID_BTN_FMT,
    ID_BTN_CMT,
    ID_BTN_FIND,
    ID_BTN_FONT_DOWN,
    ID_BTN_FONT_UP,
    ID_BTN_GITHUB,
    ID_BTN_CLEAR,
    ID_BTN_COPY,
    ID_BTN_SEND,
    ID_CMB_LANG,
    ID_CMB_MODE,
    ID_EDITOR,
    ID_GUTTER,
    ID_TERM_OUT,
    ID_TERM_IN,
    ID_STATUS,
    ID_TIMER_HIGHLIGHT = 2001,
    ID_TIMER_STATUS = 2002
};

// Custom messages from worker thread
constexpr UINT WM_APP_TERM_APPEND = WM_APP + 1;
constexpr UINT WM_APP_RUN_DONE    = WM_APP + 2;

struct TermChunk {
    std::wstring text;
    bool isError;
};

struct RunDoneInfo {
    std::wstring engine;
    DWORD ms;
};

struct EditorTab {
    std::wstring title;
    std::wstring path;
    int langIdx = 0;
    std::wstring text;
    bool dirty = false;
};

struct AppState {
    HWND hMain = nullptr;
    HWND hBtnRun = nullptr, hBtnNew = nullptr, hBtnOpen = nullptr, hBtnSave = nullptr;
    HWND hBtnFmt = nullptr, hBtnCmt = nullptr, hBtnFind = nullptr;
    HWND hBtnFontDn = nullptr, hBtnFontUp = nullptr, hBtnGh = nullptr;
    HWND hCmbLang = nullptr, hCmbMode = nullptr;
    HWND hGutter = nullptr, hEditor = nullptr;
    HWND hTermOut = nullptr, hTermIn = nullptr;
    HWND hBtnCopy = nullptr, hBtnClear = nullptr, hBtnSend = nullptr;
    HWND hStatus = nullptr;

    HBRUSH brApp = nullptr, brBar = nullptr, brPanel = nullptr, brEditor = nullptr;
    HBRUSH brGutter = nullptr, brTerm = nullptr, brAccent = nullptr;
    HFONT fUi = nullptr, fUiBold = nullptr, fMono = nullptr, fMonoSmall = nullptr;

    std::vector<LanguageSpec> langs;
    std::vector<EditorTab> tabs;
    int activeTab = 0;
    RunMode runMode = RunMode::AUTO;
    int fontPt = 11;
    bool recoloring = false;
    bool running = false;
    bool termBusy = false;
    std::wstring lastEngine = L"TERMINAL";
    std::unique_ptr<Runner::ActiveSession> session;

    int headerH = 44;
    int tabsH = 30;
    int termHdrH = 30;
    int termInH = 32;
    int statusH = 26;
    int splitRatioPct = 62; // editor height %
    bool draggingSplit = false;
    int splitY = 0;
};

static AppState* g = nullptr;

// Forward declarations
static void layoutControls(HWND hWnd);
static void updateEditorFont();
static void triggerHighlight(bool immediate = false);
static void updateStatusBar();
static void saveCurrentTabToMem();
static void loadTabIntoEditor(int idx);
static void doRunOrStop();
static void doSave(bool saveAs);
static void doOpen();
static void doNewTab(int langIdx = -1);
static void doFormat();
static void doToggleComment();
static void doFindDialog();
static void appendTerminal(const std::wstring& txt, bool isErr);
static void clearTerminal();

static int dpiScale(HWND hWnd, int px) {
    UINT dpi = GetDpiForWindow(hWnd);
    if (dpi == 0) dpi = 96;
    return MulDiv(px, (int)dpi, 96);
}

static HFONT makeFont(HWND hWnd, const wchar_t* face, int pt, int weight = FW_NORMAL) {
    UINT dpi = GetDpiForWindow(hWnd);
    if (dpi == 0) dpi = 96;
    int h = -MulDiv(pt, (int)dpi, 72);
    return CreateFontW(h, 0, 0, 0, weight, FALSE, FALSE, FALSE,
                       DEFAULT_CHARSET, OUT_DEFAULT_PRECIS, CLIP_DEFAULT_PRECIS,
                       CLEARTYPE_QUALITY, DEFAULT_PITCH | FF_DONTCARE, face);
}

static void saveCurrentTabToMem() {
    if (!g || g->tabs.empty() || !g->hEditor) return;
    g->tabs[g->activeTab].text = getRichEditText(g->hEditor);
}

static void setRichEditTextPlain(HWND hEdit, const std::wstring& text) {
    g->recoloring = true;
    SendMessageW(hEdit, WM_SETREDRAW, FALSE, 0);
    SETTEXTEX st = { ST_DEFAULT, 1200 };
    SendMessageW(hEdit, EM_SETTEXTEX, (WPARAM)&st, (LPARAM)text.c_str());
    CHARFORMAT2W cf = {};
    cf.cbSize = sizeof(cf);
    cf.dwMask = CFM_COLOR | CFM_FACE | CFM_SIZE | CFM_BOLD | CFM_ITALIC;
    cf.crTextColor = Theme::INK;
    wcscpy_s(cf.szFaceName, L"Consolas");
    cf.yHeight = g->fontPt * 20;
    SendMessageW(hEdit, EM_SETCHARFORMAT, SCF_ALL, (LPARAM)&cf);
    SendMessageW(hEdit, EM_SETSEL, 0, 0);
    SendMessageW(hEdit, WM_SETREDRAW, TRUE, 0);
    InvalidateRect(hEdit, nullptr, TRUE);
    g->recoloring = false;
}

static void loadTabIntoEditor(int idx) {
    if (idx < 0 || idx >= (int)g->tabs.size()) return;
    g->activeTab = idx;
    auto& tab = g->tabs[idx];
    SendMessageW(g->hCmbLang, CB_SETCURSEL, tab.langIdx, 0);
    setRichEditTextPlain(g->hEditor, tab.text);
    triggerHighlight(true);
    InvalidateRect(g->hGutter, nullptr, TRUE);
    InvalidateRect(g->hMain, nullptr, FALSE);
    updateStatusBar();
}

static void triggerHighlight(bool immediate) {
    if (immediate) {
        KillTimer(g->hMain, ID_TIMER_HIGHLIGHT);
        applySyntaxHighlight(g->hEditor, g->langs[g->tabs[g->activeTab].langIdx], g->recoloring);
        InvalidateRect(g->hGutter, nullptr, FALSE);
    } else {
        SetTimer(g->hMain, ID_TIMER_HIGHLIGHT, 110, nullptr);
    }
}

static void updateEditorFont() {
    if (g->fMono) DeleteObject(g->fMono);
    g->fMono = makeFont(g->hMain, L"Consolas", g->fontPt);
    SendMessageW(g->hEditor, WM_SETFONT, (WPARAM)g->fMono, TRUE);
    SendMessageW(g->hTermOut, WM_SETFONT, (WPARAM)g->fMono, TRUE);
    SendMessageW(g->hTermIn, WM_SETFONT, (WPARAM)g->fMono, TRUE);
    CHARFORMAT2W cf = {};
    cf.cbSize = sizeof(cf);
    cf.dwMask = CFM_SIZE | CFM_FACE;
    cf.yHeight = g->fontPt * 20;
    wcscpy_s(cf.szFaceName, L"Consolas");
    SendMessageW(g->hEditor, EM_SETCHARFORMAT, SCF_ALL, (LPARAM)&cf);
    SendMessageW(g->hTermOut, EM_SETCHARFORMAT, SCF_ALL, (LPARAM)&cf);
    triggerHighlight(true);
    InvalidateRect(g->hGutter, nullptr, TRUE);
}

static void getCursorLineCol(int& outLine, int& outCol) {
    CHARRANGE cr = {};
    SendMessageW(g->hEditor, EM_EXGETSEL, 0, (LPARAM)&cr);
    LRESULT lineIdx = SendMessageW(g->hEditor, EM_LINEFROMCHAR, (WPARAM)cr.cpMin, 0);
    LRESULT lineStart = SendMessageW(g->hEditor, EM_LINEINDEX, (WPARAM)lineIdx, 0);
    outLine = (int)lineIdx + 1;
    outCol = (int)(cr.cpMin - lineStart) + 1;
}

static void updateStatusBar() {
    if (!g || !g->hMain) return;
    int ln = 1, col = 1;
    getCursorLineCol(ln, col);
    auto& lang = g->langs[g->tabs[g->activeTab].langIdx];
    const wchar_t* modeStr = (g->runMode == RunMode::AUTO) ? L"Auto" : (g->runMode == RunMode::LOCAL ? L"Local" : L"Online");
    bool hasLocal = Runner::canRunLocally(lang);
    wchar_t buf[256];
    swprintf_s(buf, L"  Ln %d, Col %d   |   Spaces: 4   |   UTF-8   |   %s   |   Mode: %s%s   |   F5: Run",
               ln, col, lang.label, modeStr,
               (g->runMode == RunMode::AUTO ? (hasLocal ? L" (Local)" : L" (Online)") : L""));
    SetWindowTextW(g->hStatus, buf);
    InvalidateRect(g->hGutter, nullptr, FALSE);
}

static void appendTerminal(const std::wstring& txt, bool isErr) {
    if (!g || !g->hTermOut || txt.empty()) return;
    GETTEXTLENGTHEX tl = { GTL_NUMCHARS | GTL_DEFAULT, 1200 };
    LONG end = (LONG)SendMessageW(g->hTermOut, EM_GETTEXTLENGTHEX, (WPARAM)&tl, 0);
    SendMessageW(g->hTermOut, EM_SETSEL, end, end);
    CHARFORMAT2W cf = {};
    cf.cbSize = sizeof(cf);
    cf.dwMask = CFM_COLOR | CFM_FACE | CFM_SIZE;
    cf.crTextColor = isErr ? Theme::ERR_RED : Theme::INK;
    cf.yHeight = g->fontPt * 20;
    wcscpy_s(cf.szFaceName, L"Consolas");
    SendMessageW(g->hTermOut, EM_SETCHARFORMAT, SCF_SELECTION, (LPARAM)&cf);
    SendMessageW(g->hTermOut, EM_REPLACESEL, FALSE, (LPARAM)txt.c_str());
    SendMessageW(g->hTermOut, WM_VSCROLL, SB_BOTTOM, 0);
}

static void clearTerminal() {
    SetWindowTextW(g->hTermOut, L"");
    g->lastEngine = L"TERMINAL";
    InvalidateRect(g->hMain, nullptr, FALSE);
}

static void doRunOrStop() {
    if (g->running) {
        if (g->session) g->session->stop();
        g->running = false;
        SetWindowTextW(g->hBtnRun, L"\x25B6 Run");
        appendTerminal(L"\r\n[Stopped]\r\n", true);
        return;
    }

    saveCurrentTabToMem();
    auto& tab = g->tabs[g->activeTab];
    auto lang = g->langs[tab.langIdx];
    std::string code = wideToUtf8(normalizeCRLF(tab.text));
    wchar_t inBuf[4096] = {};
    GetWindowTextW(g->hTermIn, inBuf, 4096);
    std::string preStdin = wideToUtf8(inBuf);
    if (!preStdin.empty()) SetWindowTextW(g->hTermIn, L"");

    clearTerminal();
    g->running = true;
    g->lastEngine = L"Running…";
    SetWindowTextW(g->hBtnRun, L"\x25A0 Stop");
    InvalidateRect(g->hMain, nullptr, FALSE);

    g->session = std::make_unique<Runner::ActiveSession>();
    Runner::ActiveSession* sessPtr = g->session.get();
    RunMode mode = g->runMode;
    HWND hMain = g->hMain;

    std::thread([hMain, lang, code, preStdin, mode, sessPtr]() {
        Runner::ExecCallbacks cb;
        cb.onOutput = [hMain](const std::wstring& chunk, bool isErr) {
            auto* p = new TermChunk{ chunk, isErr };
            PostMessageW(hMain, WM_APP_TERM_APPEND, 0, (LPARAM)p);
        };
        cb.onDone = [hMain](const std::wstring& eng, DWORD ms) {
            auto* d = new RunDoneInfo{ eng, ms };
            PostMessageW(hMain, WM_APP_RUN_DONE, 0, (LPARAM)d);
        };
        Runner::executeCode(lang, code, preStdin, mode, sessPtr, cb);
    }).detach();
}

static void doNewTab(int langIdx) {
    saveCurrentTabToMem();
    if (langIdx < 0) langIdx = g->tabs[g->activeTab].langIdx;
    auto& l = g->langs[langIdx];
    EditorTab t;
    t.title = utf8ToWide(l.defaultFile);
    t.langIdx = langIdx;
    t.text = utf8ToWide(l.tmpl);
    g->tabs.push_back(t);
    loadTabIntoEditor((int)g->tabs.size() - 1);
}

static void doOpen() {
    wchar_t path[MAX_PATH] = {};
    OPENFILENAMEW ofn = { sizeof(ofn) };
    ofn.hwndOwner = g->hMain;
    ofn.lpstrFilter = L"Code Files\0*.c;*.cpp;*.h;*.java;*.py;*.js;*.ts;*.html;*.sql;*.go;*.rs;*.sh;*.json;*.txt\0All Files\0*.*\0";
    ofn.lpstrFile = path;
    ofn.nMaxFile = MAX_PATH;
    ofn.Flags = OFN_FILEMUSTEXIST | OFN_PATHMUSTEXIST;
    if (!GetOpenFileNameW(&ofn)) return;

    HANDLE h = CreateFileW(path, GENERIC_READ, FILE_SHARE_READ, nullptr, OPEN_EXISTING, FILE_ATTRIBUTE_NORMAL, nullptr);
    if (h == INVALID_HANDLE_VALUE) return;
    DWORD sz = GetFileSize(h, nullptr);
    std::string data(sz, '\0');
    DWORD rd = 0;
    ReadFile(h, &data[0], sz, &rd, nullptr);
    CloseHandle(h);
    data.resize(rd);

    saveCurrentTabToMem();
    EditorTab t;
    t.path = path;
    std::wstring wp = path;
    auto sl = wp.find_last_of(L"\\/");
    t.title = (sl != std::wstring::npos) ? wp.substr(sl + 1) : wp;
    t.langIdx = detectLangIndex(g->langs, wp);
    t.text = utf8ToWide(data);
    g->tabs.push_back(t);
    loadTabIntoEditor((int)g->tabs.size() - 1);
}

static void doSave(bool saveAs) {
    saveCurrentTabToMem();
    auto& tab = g->tabs[g->activeTab];
    std::wstring path = tab.path;
    if (saveAs || path.empty()) {
        wchar_t buf[MAX_PATH] = {};
        wcscpy_s(buf, tab.title.c_str());
        OPENFILENAMEW ofn = { sizeof(ofn) };
        ofn.hwndOwner = g->hMain;
        ofn.lpstrFilter = L"All Files\0*.*\0";
        ofn.lpstrFile = buf;
        ofn.nMaxFile = MAX_PATH;
        ofn.Flags = OFN_OVERWRITEPROMPT;
        if (!GetSaveFileNameW(&ofn)) return;
        path = buf;
    }
    if (Runner::writeUtf8File(path, wideToUtf8(normalizeCRLF(tab.text)))) {
        tab.path = path;
        auto sl = path.find_last_of(L"\\/");
        tab.title = (sl != std::wstring::npos) ? path.substr(sl + 1) : path;
        tab.dirty = false;
        tab.langIdx = detectLangIndex(g->langs, path);
        SendMessageW(g->hCmbLang, CB_SETCURSEL, tab.langIdx, 0);
        InvalidateRect(g->hMain, nullptr, FALSE);
        appendTerminal(L"[Saved: " + path + L"]\r\n", false);
    }
}

static void doFormat() {
    auto& lang = g->langs[g->tabs[g->activeTab].langIdx];
    std::wstring cur = getRichEditText(g->hEditor);
    std::wstring fmt = formatCodeBrace(cur, lang);
    setRichEditTextPlain(g->hEditor, fmt);
    triggerHighlight(true);
    updateStatusBar();
}

static void doToggleComment() {
    auto& lang = g->langs[g->tabs[g->activeTab].langIdx];
    if (!lang.commentPrefix || !lang.commentPrefix[0] || lang.id == LangId::HTML) return;
    std::wstring prefix = lang.commentPrefix;
    CHARRANGE cr = {};
    SendMessageW(g->hEditor, EM_EXGETSEL, 0, (LPARAM)&cr);
    LRESULT firstLine = SendMessageW(g->hEditor, EM_LINEFROMCHAR, cr.cpMin, 0);
    LRESULT lastLine = SendMessageW(g->hEditor, EM_LINEFROMCHAR, cr.cpMax, 0);
    LONG startPos = (LONG)SendMessageW(g->hEditor, EM_LINEINDEX, firstLine, 0);
    LONG lastStart = (LONG)SendMessageW(g->hEditor, EM_LINEINDEX, lastLine, 0);
    LONG lastLen = (LONG)SendMessageW(g->hEditor, EM_LINELENGTH, lastStart, 0);
    LONG endPos = lastStart + lastLen;

    std::wstring all = getRichEditText(g->hEditor);
    if (startPos > (LONG)all.size()) return;
    if (endPos > (LONG)all.size()) endPos = (LONG)all.size();
    std::wstring block = all.substr(startPos, endPos - startPos);

    // Split lines
    std::vector<std::wstring> lines;
    std::wstring line;
    for (wchar_t c : block) {
        if (c == L'\r') continue;
        if (c == L'\n') { lines.push_back(line); line.clear(); }
        else line.push_back(c);
    }
    lines.push_back(line);

    bool allCmt = true;
    for (auto& l : lines) {
        size_t a = l.find_first_not_of(L" \t");
        if (a != std::wstring::npos && l.compare(a, prefix.size(), prefix) != 0) { allCmt = false; break; }
    }

    std::wstring out;
    for (size_t i = 0; i < lines.size(); i++) {
        auto& l = lines[i];
        size_t a = l.find_first_not_of(L" \t");
        if (a != std::wstring::npos) {
            if (allCmt) {
                size_t rm = prefix.size();
                if (a + rm < l.size() && l[a + rm] == L' ') rm++;
                l.erase(a, rm);
            } else {
                l.insert(a, prefix + L" ");
            }
        }
        out += l;
        if (i + 1 < lines.size()) out += L"\r\n";
    }
    SendMessageW(g->hEditor, EM_SETSEL, startPos, endPos);
    SendMessageW(g->hEditor, EM_REPLACESEL, TRUE, (LPARAM)out.c_str());
    triggerHighlight(true);
}

static void doFindDialog() {
    static wchar_t findBuf[256] = {};
    // Quick Find using current selection or dialog prompt via MessageBox fallback -> simple next search
    CHARRANGE cr = {};
    SendMessageW(g->hEditor, EM_EXGETSEL, 0, (LPARAM)&cr);
    if (cr.cpMax > cr.cpMin && (cr.cpMax - cr.cpMin) < 120) {
        std::wstring all = getRichEditText(g->hEditor);
        std::wstring q = all.substr(cr.cpMin, cr.cpMax - cr.cpMin);
        wcsncpy_s(findBuf, q.c_str(), _TRUNCATE);
        size_t next = all.find(q, cr.cpMax);
        if (next == std::wstring::npos) next = all.find(q, 0);
        if (next != std::wstring::npos) {
            SendMessageW(g->hEditor, EM_SETSEL, (WPARAM)next, (LPARAM)(next + q.size()));
            SendMessageW(g->hEditor, EM_SCROLLCARET, 0, 0);
        }
    } else if (findBuf[0]) {
        std::wstring all = getRichEditText(g->hEditor);
        size_t next = all.find(findBuf, cr.cpMax);
        if (next == std::wstring::npos) next = all.find(findBuf, 0);
        if (next != std::wstring::npos) {
            SendMessageW(g->hEditor, EM_SETSEL, (WPARAM)next, (LPARAM)(next + wcslen(findBuf)));
            SendMessageW(g->hEditor, EM_SCROLLCARET, 0, 0);
        }
    } else {
        MessageBoxW(g->hMain, L"Select any word in the editor and press Ctrl+F (or click Find) to jump to its next occurrence.", L"Day Coder Find", MB_OK | MB_ICONINFORMATION);
    }
}

static void insertIndentOrOutdent(bool outdent) {
    CHARRANGE cr = {};
    SendMessageW(g->hEditor, EM_EXGETSEL, 0, (LPARAM)&cr);
    if (!outdent && cr.cpMin == cr.cpMax) {
        LRESULT lineIdx = SendMessageW(g->hEditor, EM_LINEFROMCHAR, cr.cpMin, 0);
        LRESULT lineStart = SendMessageW(g->hEditor, EM_LINEINDEX, lineIdx, 0);
        int col = (int)(cr.cpMin - lineStart);
        int spaces = 4 - (col % 4);
        std::wstring pad(spaces, L' ');
        SendMessageW(g->hEditor, EM_REPLACESEL, TRUE, (LPARAM)pad.c_str());
        return;
    }
    LRESULT first = SendMessageW(g->hEditor, EM_LINEFROMCHAR, cr.cpMin, 0);
    LRESULT last = SendMessageW(g->hEditor, EM_LINEFROMCHAR, cr.cpMax, 0);
    LONG startPos = (LONG)SendMessageW(g->hEditor, EM_LINEINDEX, first, 0);
    LONG lastStart = (LONG)SendMessageW(g->hEditor, EM_LINEINDEX, last, 0);
    LONG endPos = lastStart + (LONG)SendMessageW(g->hEditor, EM_LINELENGTH, lastStart, 0);
    std::wstring all = getRichEditText(g->hEditor);
    std::wstring block = all.substr(startPos, endPos - startPos);
    std::wstring out;
    std::wstring line;
    for (size_t i = 0; i <= block.size(); i++) {
        wchar_t c = (i < block.size()) ? block[i] : L'\n';
        if (c == L'\r') continue;
        if (c == L'\n') {
            if (outdent) {
                int rm = 0;
                while (rm < 4 && rm < (int)line.size() && line[rm] == L' ') rm++;
                if (rm == 0 && !line.empty() && line[0] == L'\t') rm = 1;
                out += line.substr(rm);
            } else {
                out += L"    " + line;
            }
            if (i < block.size()) out += L"\r\n";
            line.clear();
        } else line.push_back(c);
    }
    SendMessageW(g->hEditor, EM_SETSEL, startPos, endPos);
    SendMessageW(g->hEditor, EM_REPLACESEL, TRUE, (LPARAM)out.c_str());
    triggerHighlight(false);
}

static LRESULT CALLBACK EditorSubclassProc(HWND hWnd, UINT msg, WPARAM wParam, LPARAM lParam,
                                           UINT_PTR, DWORD_PTR) {
    if (msg == WM_KEYDOWN) {
        bool ctrl = (GetKeyState(VK_CONTROL) & 0x8000) != 0;
        bool shift = (GetKeyState(VK_SHIFT) & 0x8000) != 0;

        if (wParam == VK_TAB) {
            insertIndentOrOutdent(shift);
            return 0;
        }
        if (wParam == VK_F5 || (ctrl && wParam == VK_RETURN)) {
            doRunOrStop();
            return 0;
        }
        if (ctrl && wParam == 'S') { doSave(shift); return 0; }
        if (ctrl && wParam == 'O') { doOpen(); return 0; }
        if (ctrl && wParam == 'N') { doNewTab(); return 0; }
        if (ctrl && wParam == 'F') {
            if (shift) doFormat(); else doFindDialog();
            return 0;
        }
        if (ctrl && wParam == VK_OEM_2) { doToggleComment(); return 0; } // Ctrl+/
        if (ctrl && (wParam == VK_OEM_PLUS || wParam == VK_ADD)) {
            g->fontPt = std::min(22, g->fontPt + 1); updateEditorFont(); return 0;
        }
        if (ctrl && (wParam == VK_OEM_MINUS || wParam == VK_SUBTRACT)) {
            g->fontPt = std::max(8, g->fontPt - 1); updateEditorFont(); return 0;
        }
        if (wParam == VK_RETURN && !ctrl) {
            CHARRANGE cr = {};
            SendMessageW(hWnd, EM_EXGETSEL, 0, (LPARAM)&cr);
            std::wstring text = getRichEditText(hWnd);
            LRESULT lineIdx = SendMessageW(hWnd, EM_LINEFROMCHAR, cr.cpMin, 0);
            LRESULT lineStart = SendMessageW(hWnd, EM_LINEINDEX, lineIdx, 0);
            std::wstring before = (cr.cpMin >= lineStart && cr.cpMin <= (LONG)text.size())
                ? text.substr(lineStart, cr.cpMin - lineStart) : L"";
            std::wstring baseIndent;
            for (wchar_t c : before) {
                if (c == L' ') baseIndent.push_back(L' ');
                else if (c == L'\t') baseIndent += L"    ";
                else break;
            }
            size_t last = before.find_last_not_of(L" \t");
            wchar_t lastCh = (last != std::wstring::npos) ? before[last] : 0;
            wchar_t nextCh = (cr.cpMax < (LONG)text.size()) ? text[cr.cpMax] : 0;

            bool isPair = (lastCh == L'{' && nextCh == L'}') || (lastCh == L'(' && nextCh == L')') || (lastCh == L'[' && nextCh == L']');
            if (isPair) {
                std::wstring ins = L"\r\n" + baseIndent + L"    \r\n" + baseIndent;
                SendMessageW(hWnd, EM_REPLACESEL, TRUE, (LPARAM)ins.c_str());
                LONG newPos = cr.cpMin + 2 + (LONG)baseIndent.size() + 4;
                SendMessageW(hWnd, EM_SETSEL, newPos, newPos);
                triggerHighlight(false);
                updateStatusBar();
                return 0;
            }
            bool opens = (lastCh == L'{' || lastCh == L'(' || lastCh == L'[' || lastCh == L':');
            std::wstring ins = L"\r\n" + baseIndent + (opens ? L"    " : L"");
            SendMessageW(hWnd, EM_REPLACESEL, TRUE, (LPARAM)ins.c_str());
            triggerHighlight(false);
            updateStatusBar();
            return 0;
        }
        if (wParam == VK_BACK) {
            CHARRANGE cr = {};
            SendMessageW(hWnd, EM_EXGETSEL, 0, (LPARAM)&cr);
            if (cr.cpMin == cr.cpMax && cr.cpMin > 0) {
                std::wstring text = getRichEditText(hWnd);
                if (cr.cpMin < (LONG)text.size()) {
                    wchar_t l = text[cr.cpMin - 1], r = text[cr.cpMin];
                    if ((l == L'{' && r == L'}') || (l == L'(' && r == L')') || (l == L'[' && r == L']') ||
                        (l == L'"' && r == L'"') || (l == L'\'' && r == L'\'')) {
                        SendMessageW(hWnd, EM_SETSEL, cr.cpMin - 1, cr.cpMin + 1);
                        SendMessageW(hWnd, EM_REPLACESEL, TRUE, (LPARAM)L"");
                        triggerHighlight(false);
                        return 0;
                    }
                }
            }
        }
    } else if (msg == WM_CHAR) {
        wchar_t ch = (wchar_t)wParam;
        if (ch == L'{' || ch == L'(' || ch == L'[' || ch == L'"' || ch == L'\'') {
            CHARRANGE cr = {};
            SendMessageW(hWnd, EM_EXGETSEL, 0, (LPARAM)&cr);
            if (cr.cpMin == cr.cpMax) {
                std::wstring text = getRichEditText(hWnd);
                wchar_t after = (cr.cpMin < (LONG)text.size()) ? text[cr.cpMin] : 0;
                if ((ch == L'"' || ch == L'\'') && after == ch) {
                    SendMessageW(hWnd, EM_SETSEL, cr.cpMin + 1, cr.cpMin + 1);
                    return 0;
                }
                wchar_t closeCh = (ch == L'{') ? L'}' : (ch == L'(') ? L')' : (ch == L'[') ? L']' : ch;
                bool isQuote = (ch == L'"' || ch == L'\'');
                bool ok = !isQuote || (!iswalnum(after) && after != L'_');
                if (ok) {
                    wchar_t pair[3] = { ch, closeCh, 0 };
                    SendMessageW(hWnd, EM_REPLACESEL, TRUE, (LPARAM)pair);
                    SendMessageW(hWnd, EM_SETSEL, cr.cpMin + 1, cr.cpMin + 1);
                    triggerHighlight(false);
                    return 0;
                }
            }
        } else if (ch == L'}' || ch == L')' || ch == L']') {
            CHARRANGE cr = {};
            SendMessageW(hWnd, EM_EXGETSEL, 0, (LPARAM)&cr);
            if (cr.cpMin == cr.cpMax) {
                std::wstring text = getRichEditText(hWnd);
                wchar_t after = (cr.cpMin < (LONG)text.size()) ? text[cr.cpMin] : 0;
                if (after == ch) {
                    SendMessageW(hWnd, EM_SETSEL, cr.cpMin + 1, cr.cpMin + 1);
                    return 0;
                }
                if (ch == L'}') {
                    LRESULT ls = SendMessageW(hWnd, EM_LINEINDEX, -1, 0);
                    if (cr.cpMin - ls >= 4) {
                        std::wstring pref = text.substr(ls, cr.cpMin - ls);
                        bool allSp = std::all_of(pref.begin(), pref.end(), [](wchar_t c){ return c == L' '; });
                        if (allSp) {
                            SendMessageW(hWnd, EM_SETSEL, cr.cpMin - 4, cr.cpMin);
                            SendMessageW(hWnd, EM_REPLACESEL, TRUE, (LPARAM)L"}");
                            triggerHighlight(false);
                            return 0;
                        }
                    }
                }
            }
        }
    }

    LRESULT res = DefSubclassProc(hWnd, msg, wParam, lParam);
    if (msg == WM_KEYUP || msg == WM_LBUTTONUP || msg == WM_VSCROLL || msg == WM_MOUSEWHEEL) {
        SetTimer(g->hMain, ID_TIMER_STATUS, 30, nullptr);
    }
    return res;
}

static LRESULT CALLBACK TermInputSubclass(HWND hWnd, UINT msg, WPARAM wParam, LPARAM lParam,
                                          UINT_PTR, DWORD_PTR) {
    if (msg == WM_KEYDOWN && wParam == VK_RETURN) {
        wchar_t buf[2048] = {};
        GetWindowTextW(hWnd, buf, 2048);
        SetWindowTextW(hWnd, L"");
        std::wstring line = buf;
        appendTerminal(line + L"\r\n", false);
        if (g->running && g->session) {
            g->session->sendLine(wideToUtf8(line));
        }
        return 0;
    }
    return DefSubclassProc(hWnd, msg, wParam, lParam);
}

static LRESULT CALLBACK GutterProc(HWND hWnd, UINT msg, WPARAM wParam, LPARAM lParam) {
    if (msg == WM_PAINT) {
        PAINTSTRUCT ps;
        HDC hdc = BeginPaint(hWnd, &ps);
        RECT rc;
        GetClientRect(hWnd, &rc);
        FillRect(hdc, &rc, g->brGutter);

        // Right divider line
        HPEN pen = CreatePen(PS_SOLID, 1, Theme::BORDER);
        HPEN oldP = (HPEN)SelectObject(hdc, pen);
        MoveToEx(hdc, rc.right - 1, 0, nullptr);
        LineTo(hdc, rc.right - 1, rc.bottom);
        SelectObject(hdc, oldP);
        DeleteObject(pen);

        if (g->hEditor) {
            SetBkMode(hdc, TRANSPARENT);
            HFONT oldF = (HFONT)SelectObject(hdc, g->fMono);
            TEXTMETRICW tm;
            GetTextMetricsW(hdc, &tm);
            int lineH = tm.tmHeight + tm.tmExternalLeading;
            if (lineH < 12) lineH = 16;

            int firstLine = (int)SendMessageW(g->hEditor, EM_GETFIRSTVISIBLELINE, 0, 0);
            int totalLines = (int)SendMessageW(g->hEditor, EM_GETLINECOUNT, 0, 0);
            int curLine = 1, curCol = 1;
            getCursorLineCol(curLine, curCol);

            RECT editRc = {};
            SendMessageW(g->hEditor, EM_GETRECT, 0, (LPARAM)&editRc);
            int y = editRc.top;

            for (int ln = firstLine; ln < totalLines && y < rc.bottom; ln++) {
                bool active = (ln + 1 == curLine);
                SetTextColor(hdc, active ? Theme::ACCENT : Theme::MUTED);
                wchar_t num[16];
                swprintf_s(num, L"%d", ln + 1);
                RECT lr = { 0, y, rc.right - dpiScale(hWnd, 8), y + lineH };
                DrawTextW(hdc, num, -1, &lr, DT_RIGHT | DT_TOP | DT_SINGLELINE);
                y += lineH;
            }
            SelectObject(hdc, oldF);
        }
        EndPaint(hWnd, &ps);
        return 0;
    }
    return DefWindowProcW(hWnd, msg, wParam, lParam);
}

static void drawButton(LPDRAWITEMSTRUCT dis, bool isAccent, bool isDanger = false) {
    RECT rc = dis->rcItem;
    bool pressed = (dis->itemState & ODS_SELECTED) != 0;
    COLORREF bg = isDanger ? RGB(220, 38, 38)
                : isAccent ? (pressed ? RGB(6, 182, 212) : Theme::ACCENT)
                : (pressed ? RGB(28, 56, 74) : Theme::BG_PANEL);
    COLORREF fg = isAccent ? Theme::ACCENT_DK : (isDanger ? RGB(255,255,255) : Theme::INK);
    COLORREF bd = (isAccent || isDanger) ? bg : Theme::BORDER;

    HBRUSH br = CreateSolidBrush(bg);
    HPEN pen = CreatePen(PS_SOLID, 1, bd);
    HBRUSH ob = (HBRUSH)SelectObject(dis->hDC, br);
    HPEN op = (HPEN)SelectObject(dis->hDC, pen);
    RoundRect(dis->hDC, rc.left, rc.top, rc.right, rc.bottom, 10, 10);
    SelectObject(dis->hDC, ob);
    SelectObject(dis->hDC, op);
    DeleteObject(br);
    DeleteObject(pen);

    wchar_t text[64] = {};
    GetWindowTextW(dis->hwndItem, text, 64);
    SetBkMode(dis->hDC, TRANSPARENT);
    SetTextColor(dis->hDC, fg);
    HFONT of = (HFONT)SelectObject(dis->hDC, isAccent || isDanger ? g->fUiBold : g->fUi);
    DrawTextW(dis->hDC, text, -1, &rc, DT_CENTER | DT_VCENTER | DT_SINGLELINE);
    SelectObject(dis->hDC, of);
}

static void layoutControls(HWND hWnd) {
    if (!g || !g->hEditor) return;
    RECT rc;
    GetClientRect(hWnd, &rc);
    int w = rc.right, h = rc.bottom;
    int hh = dpiScale(hWnd, g->headerH);
    int th = dpiScale(hWnd, g->tabsH);
    int termHh = dpiScale(hWnd, g->termHdrH);
    int termIh = dpiScale(hWnd, g->termInH);
    int stH = dpiScale(hWnd, g->statusH);
    int pad = dpiScale(hWnd, 8);
    int gap = dpiScale(hWnd, 5);
    int btnH = dpiScale(hWnd, 28);
    int by = (hh - btnH) / 2;

    // Header buttons
    int x = pad + dpiScale(hWnd, 108); // leave room for "DAY CODER" logo text
    auto place = [&](HWND ctrl, int bw) {
        MoveWindow(ctrl, x, by, dpiScale(hWnd, bw), btnH, TRUE);
        x += dpiScale(hWnd, bw) + gap;
    };
    place(g->hCmbLang, 82);
    place(g->hCmbMode, 76);
    place(g->hBtnRun, 78);
    place(g->hBtnNew, 46);
    place(g->hBtnOpen, 52);
    place(g->hBtnSave, 50);
    place(g->hBtnFmt, 60);
    place(g->hBtnCmt, 36);
    place(g->hBtnFind, 46);
    place(g->hBtnFontDn, 34);
    place(g->hBtnFontUp, 34);
    int ghW = dpiScale(hWnd, 68);
    if (w - pad - ghW > x) MoveWindow(g->hBtnGh, w - pad - ghW, by, ghW, btnH, TRUE);

    // Editor + Terminal split
    int bodyTop = hh + th;
    int bodyH = std::max(120, h - bodyTop - stH);
    int splitGap = dpiScale(hWnd, 6);
    int edH = (bodyH * g->splitRatioPct) / 100;
    edH = std::max(dpiScale(hWnd, 90), std::min(bodyH - dpiScale(hWnd, 110), edH));
    g->splitY = bodyTop + edH;

    int gutterW = dpiScale(hWnd, 46);
    MoveWindow(g->hGutter, 0, bodyTop, gutterW, edH, TRUE);
    MoveWindow(g->hEditor, gutterW, bodyTop, w - gutterW, edH, TRUE);

    int termTop = g->splitY + splitGap;
    int termOutTop = termTop + termHh;
    int termOutH = std::max(40, h - stH - termOutTop - termIh - dpiScale(hWnd, 4));
    MoveWindow(g->hTermOut, pad, termOutTop, w - pad * 2, termOutH, TRUE);

    int tbW = dpiScale(hWnd, 52), tbH = dpiScale(hWnd, 22);
    int tbY = termTop + (termHh - tbH) / 2;
    MoveWindow(g->hBtnCopy, w - pad - tbW * 2 - gap, tbY, tbW, tbH, TRUE);
    MoveWindow(g->hBtnClear, w - pad - tbW, tbY, tbW, tbH, TRUE);

    int inY = h - stH - termIh - dpiScale(hWnd, 2);
    int sendW = dpiScale(hWnd, 62);
    MoveWindow(g->hTermIn, pad, inY, w - pad * 2 - sendW - gap, termIh - dpiScale(hWnd, 4), TRUE);
    MoveWindow(g->hBtnSend, w - pad - sendW, inY, sendW, termIh - dpiScale(hWnd, 4), TRUE);

    MoveWindow(g->hStatus, 0, h - stH, w, stH, TRUE);
    InvalidateRect(hWnd, nullptr, TRUE);
}

static LRESULT CALLBACK MainWndProc(HWND hWnd, UINT msg, WPARAM wParam, LPARAM lParam) {
    switch (msg) {
        case WM_CREATE: {
            g->hMain = hWnd;
            g->brApp    = CreateSolidBrush(Theme::BG_APP);
            g->brBar    = CreateSolidBrush(Theme::BG_BAR);
            g->brPanel  = CreateSolidBrush(Theme::BG_PANEL);
            g->brEditor = CreateSolidBrush(Theme::BG_EDITOR);
            g->brGutter = CreateSolidBrush(Theme::BG_GUTTER);
            g->brTerm   = CreateSolidBrush(Theme::BG_TERM);
            g->brAccent = CreateSolidBrush(Theme::ACCENT);

            g->fUi      = makeFont(hWnd, L"Segoe UI", 9, FW_NORMAL);
            g->fUiBold  = makeFont(hWnd, L"Segoe UI", 9, FW_BOLD);
            g->fMono    = makeFont(hWnd, L"Consolas", g->fontPt, FW_NORMAL);

            // Dark titlebar (Windows 10 2004+ / Windows 11)
            BOOL dark = TRUE;
            DwmSetWindowAttribute(hWnd, 20 /*DWMWA_USE_IMMERSIVE_DARK_MODE*/, &dark, sizeof(dark));

            auto mkBtn = [&](const wchar_t* label, CtrlId id) {
                HWND b = CreateWindowW(L"BUTTON", label, WS_CHILD | WS_VISIBLE | BS_OWNERDRAW,
                                       0, 0, 10, 10, hWnd, (HMENU)(INT_PTR)id, nullptr, nullptr);
                SendMessageW(b, WM_SETFONT, (WPARAM)g->fUi, TRUE);
                return b;
            };

            g->hCmbLang = CreateWindowW(L"COMBOBOX", L"", WS_CHILD | WS_VISIBLE | CBS_DROPDOWNLIST | WS_VSCROLL,
                                        0, 0, 80, 260, hWnd, (HMENU)(INT_PTR)ID_CMB_LANG, nullptr, nullptr);
            SendMessageW(g->hCmbLang, WM_SETFONT, (WPARAM)g->fUi, TRUE);
            for (auto& l : g->langs) SendMessageW(g->hCmbLang, CB_ADDSTRING, 0, (LPARAM)l.label);

            g->hCmbMode = CreateWindowW(L"COMBOBOX", L"", WS_CHILD | WS_VISIBLE | CBS_DROPDOWNLIST,
                                        0, 0, 80, 160, hWnd, (HMENU)(INT_PTR)ID_CMB_MODE, nullptr, nullptr);
            SendMessageW(g->hCmbMode, WM_SETFONT, (WPARAM)g->fUi, TRUE);
            SendMessageW(g->hCmbMode, CB_ADDSTRING, 0, (LPARAM)L"Auto");
            SendMessageW(g->hCmbMode, CB_ADDSTRING, 0, (LPARAM)L"Local");
            SendMessageW(g->hCmbMode, CB_ADDSTRING, 0, (LPARAM)L"Online");
            SendMessageW(g->hCmbMode, CB_SETCURSEL, 0, 0);

            g->hBtnRun    = mkBtn(L"\x25B6 Run", ID_BTN_RUN);
            g->hBtnNew    = mkBtn(L"New", ID_BTN_NEW);
            g->hBtnOpen   = mkBtn(L"Open", ID_BTN_OPEN);
            g->hBtnSave   = mkBtn(L"Save", ID_BTN_SAVE);
            g->hBtnFmt    = mkBtn(L"Format", ID_BTN_FMT);
            g->hBtnCmt    = mkBtn(L"//", ID_BTN_CMT);
            g->hBtnFind   = mkBtn(L"Find", ID_BTN_FIND);
            g->hBtnFontDn = mkBtn(L"A-", ID_BTN_FONT_DOWN);
            g->hBtnFontUp = mkBtn(L"A+", ID_BTN_FONT_UP);
            g->hBtnGh     = mkBtn(L"GitHub", ID_BTN_GITHUB);

            g->hGutter = CreateWindowW(L"DayCoderGutter", L"", WS_CHILD | WS_VISIBLE,
                                       0, 0, 44, 100, hWnd, (HMENU)(INT_PTR)ID_GUTTER, nullptr, nullptr);

            g->hEditor = CreateWindowExW(0, L"RICHEDIT50W", L"",
                                         WS_CHILD | WS_VISIBLE | WS_VSCROLL | WS_HSCROLL | ES_MULTILINE | ES_AUTOVSCROLL | ES_AUTOHSCROLL | ES_WANTRETURN | ES_NOHIDESEL,
                                         0, 0, 100, 100, hWnd, (HMENU)(INT_PTR)ID_EDITOR, nullptr, nullptr);
            SendMessageW(g->hEditor, EM_SETBKGNDCOLOR, 0, Theme::BG_EDITOR);
            SendMessageW(g->hEditor, WM_SETFONT, (WPARAM)g->fMono, TRUE);
            SendMessageW(g->hEditor, EM_SETEVENTMASK, 0, ENM_CHANGE | ENM_SELCHANGE | ENM_SCROLL);
            SendMessageW(g->hEditor, EM_EXLIMITTEXT, 0, 10 * 1024 * 1024);
            SetWindowSubclass(g->hEditor, EditorSubclassProc, 1, 0);

            g->hTermOut = CreateWindowExW(0, L"RICHEDIT50W", L"",
                                          WS_CHILD | WS_VISIBLE | WS_VSCROLL | ES_MULTILINE | ES_READONLY | ES_AUTOVSCROLL,
                                          0, 0, 100, 100, hWnd, (HMENU)(INT_PTR)ID_TERM_OUT, nullptr, nullptr);
            SendMessageW(g->hTermOut, EM_SETBKGNDCOLOR, 0, Theme::BG_TERM);
            SendMessageW(g->hTermOut, WM_SETFONT, (WPARAM)g->fMono, TRUE);

            g->hTermIn = CreateWindowExW(WS_EX_CLIENTEDGE, L"EDIT", L"",
                                         WS_CHILD | WS_VISIBLE | ES_AUTOHSCROLL,
                                         0, 0, 100, 24, hWnd, (HMENU)(INT_PTR)ID_TERM_IN, nullptr, nullptr);
            SendMessageW(g->hTermIn, WM_SETFONT, (WPARAM)g->fMono, TRUE);
            SendMessageW(g->hTermIn, EM_SETCUEBANNER, TRUE, (LPARAM)L"Type stdin here and press Enter...");
            SetWindowSubclass(g->hTermIn, TermInputSubclass, 2, 0);

            g->hBtnCopy  = mkBtn(L"Copy", ID_BTN_COPY);
            g->hBtnClear = mkBtn(L"Clear", ID_BTN_CLEAR);
            g->hBtnSend  = mkBtn(L"Send", ID_BTN_SEND);

            g->hStatus = CreateWindowW(L"STATIC", L"", WS_CHILD | WS_VISIBLE | SS_CENTERIMAGE,
                                       0, 0, 100, 24, hWnd, (HMENU)(INT_PTR)ID_STATUS, nullptr, nullptr);
            SendMessageW(g->hStatus, WM_SETFONT, (WPARAM)g->fUi, TRUE);

            // Starter tabs (C, Python, JS, HTML)
            for (int li : { 0, 3, 4, 5 }) {
                EditorTab t;
                t.title = utf8ToWide(g->langs[li].defaultFile);
                t.langIdx = li;
                t.text = utf8ToWide(g->langs[li].tmpl);
                g->tabs.push_back(t);
            }
            layoutControls(hWnd);
            loadTabIntoEditor(0);
            appendTerminal(L"Day Coder v3.2.0 ready — Auto mode uses local compilers if installed on PATH, otherwise runs online via Wandbox HTTPS.\r\n", false);
            SetFocus(g->hEditor);
            return 0;
        }

        case WM_SIZE:
            layoutControls(hWnd);
            return 0;

        case WM_PAINT: {
            PAINTSTRUCT ps;
            HDC hdc = BeginPaint(hWnd, &ps);
            RECT rc;
            GetClientRect(hWnd, &rc);
            FillRect(hdc, &rc, g->brApp);

            int hh = dpiScale(hWnd, g->headerH);
            int th = dpiScale(hWnd, g->tabsH);
            int termHh = dpiScale(hWnd, g->termHdrH);

            // Header bar
            RECT hrc = { 0, 0, rc.right, hh };
            FillRect(hdc, &hrc, g->brBar);
            SetBkMode(hdc, TRANSPARENT);
            SetTextColor(hdc, Theme::ACCENT);
            HFONT of = (HFONT)SelectObject(hdc, g->fUiBold);
            RECT logoRc = { dpiScale(hWnd, 12), 0, dpiScale(hWnd, 110), hh };
            DrawTextW(hdc, L"DAY CODER", -1, &logoRc, DT_LEFT | DT_VCENTER | DT_SINGLELINE);

            // Tabs bar
            RECT trc = { 0, hh, rc.right, hh + th };
            FillRect(hdc, &trc, g->brApp);
            int tx = dpiScale(hWnd, 8);
            SelectObject(hdc, g->fUi);
            for (size_t i = 0; i < g->tabs.size(); i++) {
                bool cur = ((int)i == g->activeTab);
                int tw = dpiScale(hWnd, std::max(72, (int)g->tabs[i].title.size() * 8 + 30));
                RECT tabRc = { tx, hh + dpiScale(hWnd, 3), tx + tw, hh + th };
                FillRect(hdc, &tabRc, cur ? g->brEditor : g->brPanel);
                if (cur) {
                    RECT topLn = { tabRc.left, tabRc.top, tabRc.right, tabRc.top + 2 };
                    FillRect(hdc, &topLn, g->brAccent);
                }
                SetTextColor(hdc, cur ? Theme::INK : Theme::MUTED);
                std::wstring label = g->tabs[i].title;
                RECT txtRc = { tabRc.left + 8, tabRc.top, tabRc.right - 20, tabRc.bottom };
                DrawTextW(hdc, label.c_str(), -1, &txtRc, DT_LEFT | DT_VCENTER | DT_SINGLELINE | DT_END_ELLIPSIS);
                if (g->tabs.size() > 1) {
                    RECT clRc = { tabRc.right - 20, tabRc.top, tabRc.right - 4, tabRc.bottom };
                    SetTextColor(hdc, Theme::MUTED);
                    DrawTextW(hdc, L"\x00D7", -1, &clRc, DT_CENTER | DT_VCENTER | DT_SINGLELINE);
                }
                tx += tw + dpiScale(hWnd, 4);
            }
            // "+" new tab button
            RECT plusRc = { tx, hh + dpiScale(hWnd, 5), tx + dpiScale(hWnd, 26), hh + th - 2 };
            FillRect(hdc, &plusRc, g->brPanel);
            SetTextColor(hdc, Theme::ACCENT);
            DrawTextW(hdc, L"+", -1, &plusRc, DT_CENTER | DT_VCENTER | DT_SINGLELINE);

            // Splitter bar
            RECT spRc = { 0, g->splitY, rc.right, g->splitY + dpiScale(hWnd, 6) };
            FillRect(hdc, &spRc, g->brApp);
            // Terminal header
            RECT thRc = { 0, g->splitY + dpiScale(hWnd, 6), rc.right, g->splitY + dpiScale(hWnd, 6) + termHh };
            FillRect(hdc, &thRc, g->brBar);
            SetTextColor(hdc, g->running ? Theme::ACCENT : Theme::MUTED);
            SelectObject(hdc, g->fUiBold);
            RECT thTxt = { dpiScale(hWnd, 12), thRc.top, rc.right - dpiScale(hWnd, 130), thRc.bottom };
            DrawTextW(hdc, g->lastEngine.c_str(), -1, &thTxt, DT_LEFT | DT_VCENTER | DT_SINGLELINE);

            SelectObject(hdc, of);
            EndPaint(hWnd, &ps);
            return 0;
        }

        case WM_LBUTTONDOWN: {
            int mx = LOWORD(lParam), my = HIWORD(lParam);
            int hh = dpiScale(hWnd, g->headerH);
            int th = dpiScale(hWnd, g->tabsH);
            // Splitter drag
            if (my >= g->splitY - 3 && my <= g->splitY + dpiScale(hWnd, 9)) {
                g->draggingSplit = true;
                SetCapture(hWnd);
                return 0;
            }
            // Tab click
            if (my >= hh && my <= hh + th) {
                int tx = dpiScale(hWnd, 8);
                for (size_t i = 0; i < g->tabs.size(); i++) {
                    int tw = dpiScale(hWnd, std::max(72, (int)g->tabs[i].title.size() * 8 + 30));
                    if (mx >= tx && mx <= tx + tw) {
                        if (g->tabs.size() > 1 && mx >= tx + tw - 20) {
                            g->tabs.erase(g->tabs.begin() + i);
                            int next = std::min((int)i, (int)g->tabs.size() - 1);
                            loadTabIntoEditor(next);
                        } else if ((int)i != g->activeTab) {
                            saveCurrentTabToMem();
                            loadTabIntoEditor((int)i);
                        }
                        return 0;
                    }
                    tx += tw + dpiScale(hWnd, 4);
                }
                if (mx >= tx && mx <= tx + dpiScale(hWnd, 26)) {
                    doNewTab();
                    return 0;
                }
            }
            break;
        }

        case WM_MOUSEMOVE:
            if (g->draggingSplit) {
                RECT rc; GetClientRect(hWnd, &rc);
                int hh = dpiScale(hWnd, g->headerH), th = dpiScale(hWnd, g->tabsH), stH = dpiScale(hWnd, g->statusH);
                int bodyTop = hh + th;
                int bodyH = std::max(120, (int)rc.bottom - bodyTop - stH);
                int my = (short)HIWORD(lParam);
                g->splitRatioPct = std::max(20, std::min(82, ((my - bodyTop) * 100) / bodyH));
                layoutControls(hWnd);
                return 0;
            }
            break;

        case WM_LBUTTONUP:
            if (g->draggingSplit) {
                g->draggingSplit = false;
                ReleaseCapture();
                return 0;
            }
            break;

        case WM_SETCURSOR: {
            POINT pt; GetCursorPos(&pt); ScreenToClient(hWnd, &pt);
            if (pt.y >= g->splitY - 3 && pt.y <= g->splitY + dpiScale(hWnd, 9)) {
                SetCursor(LoadCursorW(nullptr, IDC_SIZENS));
                return TRUE;
            }
            break;
        }

        case WM_DRAWITEM: {
            auto* dis = (LPDRAWITEMSTRUCT)lParam;
            if (dis->CtlID == ID_BTN_RUN) drawButton(dis, !g->running, g->running);
            else if (dis->CtlID == ID_BTN_SEND) drawButton(dis, true, false);
            else drawButton(dis, false, false);
            return TRUE;
        }

        case WM_CTLCOLORSTATIC: {
            HDC hdc = (HDC)wParam;
            HWND ctl = (HWND)lParam;
            if (ctl == g->hStatus) {
                SetTextColor(hdc, Theme::MUTED);
                SetBkColor(hdc, Theme::BG_BAR);
                return (LRESULT)g->brBar;
            }
            break;
        }

        case WM_CTLCOLOREDIT: {
            HDC hdc = (HDC)wParam;
            SetTextColor(hdc, Theme::INK);
            SetBkColor(hdc, Theme::BG_PANEL);
            return (LRESULT)g->brPanel;
        }

        case WM_COMMAND: {
            WORD id = LOWORD(wParam);
            WORD code = HIWORD(wParam);
            if (id == ID_EDITOR && code == EN_CHANGE && !g->recoloring) {
                triggerHighlight(false);
                updateStatusBar();
            } else if (id == ID_CMB_LANG && code == CBN_SELCHANGE) {
                int sel = (int)SendMessageW(g->hCmbLang, CB_GETCURSEL, 0, 0);
                if (sel >= 0 && sel < (int)g->langs.size()) {
                    g->tabs[g->activeTab].langIdx = sel;
                    triggerHighlight(true);
                    updateStatusBar();
                }
            } else if (id == ID_CMB_MODE && code == CBN_SELCHANGE) {
                int sel = (int)SendMessageW(g->hCmbMode, CB_GETCURSEL, 0, 0);
                g->runMode = (RunMode)sel;
                updateStatusBar();
            } else if (id == ID_BTN_RUN) doRunOrStop();
            else if (id == ID_BTN_NEW) doNewTab();
            else if (id == ID_BTN_OPEN) doOpen();
            else if (id == ID_BTN_SAVE) doSave(false);
            else if (id == ID_BTN_FMT) doFormat();
            else if (id == ID_BTN_CMT) doToggleComment();
            else if (id == ID_BTN_FIND) doFindDialog();
            else if (id == ID_BTN_FONT_DOWN) { g->fontPt = std::max(8, g->fontPt - 1); updateEditorFont(); }
            else if (id == ID_BTN_FONT_UP) { g->fontPt = std::min(22, g->fontPt + 1); updateEditorFont(); }
            else if (id == ID_BTN_GITHUB) ShellExecuteW(nullptr, L"open", L"https://github.com/RaceAnime/day-coder", nullptr, nullptr, SW_SHOWNORMAL);
            else if (id == ID_BTN_CLEAR) clearTerminal();
            else if (id == ID_BTN_COPY) {
                SendMessageW(g->hTermOut, EM_SETSEL, 0, -1);
                SendMessageW(g->hTermOut, WM_COPY, 0, 0);
                SendMessageW(g->hTermOut, EM_SETSEL, -1, -1);
            } else if (id == ID_BTN_SEND) {
                SendMessageW(g->hTermIn, WM_KEYDOWN, VK_RETURN, 0);
            }
            return 0;
        }

        case WM_NOTIFY: {
            auto* nm = (NMHDR*)lParam;
            if (nm && nm->idFrom == ID_EDITOR && nm->code == EN_SELCHANGE) {
                updateStatusBar();
            }
            return 0;
        }

        case WM_TIMER:
            if (wParam == ID_TIMER_HIGHLIGHT) {
                KillTimer(hWnd, ID_TIMER_HIGHLIGHT);
                applySyntaxHighlight(g->hEditor, g->langs[g->tabs[g->activeTab].langIdx], g->recoloring);
                InvalidateRect(g->hGutter, nullptr, FALSE);
            } else if (wParam == ID_TIMER_STATUS) {
                KillTimer(hWnd, ID_TIMER_STATUS);
                updateStatusBar();
            }
            return 0;

        case WM_APP_TERM_APPEND: {
            auto* p = (TermChunk*)lParam;
            appendTerminal(p->text, p->isError);
            delete p;
            return 0;
        }

        case WM_APP_RUN_DONE: {
            auto* d = (RunDoneInfo*)lParam;
            g->running = false;
            SetWindowTextW(g->hBtnRun, L"\x25B6 Run");
            wchar_t hdr[160];
            swprintf_s(hdr, L"%s  •  %lu ms", d->engine.c_str(), (unsigned long)d->ms);
            g->lastEngine = hdr;
            InvalidateRect(hWnd, nullptr, FALSE);
            delete d;
            return 0;
        }

        case WM_CLOSE:
            if (g->session) g->session->stop();
            DestroyWindow(hWnd);
            return 0;

        case WM_DESTROY:
            PostQuitMessage(0);
            return 0;
    }
    return DefWindowProcW(hWnd, msg, wParam, lParam);
}

int WINAPI wWinMain(HINSTANCE hInst, HINSTANCE, LPWSTR, int nCmdShow) {
    INITCOMMONCONTROLSEX icc = { sizeof(icc), ICC_STANDARD_CLASSES | ICC_BAR_CLASSES };
    InitCommonControlsEx(&icc);
    LoadLibraryW(L"msftedit.dll"); // RichEdit 4.1 (built into Windows 10/11)

    AppState state;
    state.langs = buildLanguages();
    g = &state;

    WNDCLASSEXW gc = { sizeof(gc) };
    gc.lpfnWndProc = GutterProc;
    gc.hInstance = hInst;
    gc.lpszClassName = L"DayCoderGutter";
    RegisterClassExW(&gc);

    WNDCLASSEXW wc = { sizeof(wc) };
    wc.lpfnWndProc = MainWndProc;
    wc.hInstance = hInst;
    wc.hCursor = LoadCursorW(nullptr, IDC_ARROW);
    wc.hIcon = LoadIconW(hInst, MAKEINTRESOURCEW(1));
    wc.hIconSm = LoadIconW(hInst, MAKEINTRESOURCEW(1));
    wc.lpszClassName = L"DayCoderMainWnd";
    RegisterClassExW(&wc);

    HWND hWnd = CreateWindowExW(
        0, L"DayCoderMainWnd", L"Day Coder — Windows x64",
        WS_OVERLAPPEDWINDOW, CW_USEDEFAULT, CW_USEDEFAULT, 1180, 760,
        nullptr, nullptr, hInst, nullptr);

    ShowWindow(hWnd, nCmdShow);
    UpdateWindow(hWnd);

    MSG msg;
    while (GetMessageW(&msg, nullptr, 0, 0) > 0) {
        TranslateMessage(&msg);
        DispatchMessageW(&msg);
    }
    return (int)msg.wParam;
}
