#pragma once
#include <windows.h>
#include <winhttp.h>
#include <shellapi.h>
#include <string>
#include <vector>
#include <atomic>
#include <functional>
#include "languages.h"
#include "syntax.h"

namespace Runner {

struct ExecCallbacks {
    std::function<void(const std::wstring&, bool)> onOutput; // text, isError
    std::function<void(const std::wstring&, DWORD)> onDone;  // engineLabel, elapsedMs
};

inline std::string jsonEscape(const std::string& s) {
    std::string out;
    out.reserve(s.size() + 32);
    for (unsigned char c : s) {
        switch (c) {
            case '"':  out += "\\\""; break;
            case '\\': out += "\\\\"; break;
            case '\b': out += "\\b";  break;
            case '\f': out += "\\f";  break;
            case '\n': out += "\\n";  break;
            case '\r': out += "\\r";  break;
            case '\t': out += "\\t";  break;
            default:
                if (c < 0x20) {
                    char buf[8];
                    snprintf(buf, sizeof(buf), "\\u%04x", c);
                    out += buf;
                } else {
                    out.push_back((char)c);
                }
        }
    }
    return out;
}

inline std::string jsonGetString(const std::string& json, const char* key) {
    std::string pat = std::string("\"") + key + "\"";
    size_t pos = json.find(pat);
    if (pos == std::string::npos) return "";
    pos = json.find(':', pos + pat.size());
    if (pos == std::string::npos) return "";
    pos++;
    while (pos < json.size() && (json[pos] == ' ' || json[pos] == '\t' || json[pos] == '\n' || json[pos] == '\r')) pos++;
    if (pos >= json.size() || json[pos] != '"') return "";
    pos++;
    std::string res;
    while (pos < json.size()) {
        char c = json[pos++];
        if (c == '\\' && pos < json.size()) {
            char e = json[pos++];
            switch (e) {
                case 'n': res.push_back('\n'); break;
                case 'r': res.push_back('\r'); break;
                case 't': res.push_back('\t'); break;
                case '"': res.push_back('"'); break;
                case '\\': res.push_back('\\'); break;
                case '/': res.push_back('/'); break;
                case 'u':
                    if (pos + 3 < json.size()) {
                        std::string hex = json.substr(pos, 4);
                        pos += 4;
                        unsigned int cp = 0;
                        sscanf(hex.c_str(), "%x", &cp);
                        if (cp < 0x80) res.push_back((char)cp);
                        else if (cp < 0x800) {
                            res.push_back((char)(0xC0 | (cp >> 6)));
                            res.push_back((char)(0x80 | (cp & 0x3F)));
                        } else {
                            res.push_back((char)(0xE0 | (cp >> 12)));
                            res.push_back((char)(0x80 | ((cp >> 6) & 0x3F)));
                            res.push_back((char)(0x80 | (cp & 0x3F)));
                        }
                    }
                    break;
                default: res.push_back(e); break;
            }
        } else if (c == '"') {
            break;
        } else {
            res.push_back(c);
        }
    }
    return res;
}

inline bool toolExists(const wchar_t* exeName) {
    wchar_t found[MAX_PATH];
    return SearchPathW(nullptr, exeName, nullptr, MAX_PATH, found, nullptr) > 0;
}

inline std::wstring makeTempDir() {
    wchar_t base[MAX_PATH];
    GetTempPathW(MAX_PATH, base);
    std::wstring dir = std::wstring(base) + L"DayCoderRun\\";
    CreateDirectoryW(dir.c_str(), nullptr);
    return dir;
}

inline bool writeUtf8File(const std::wstring& path, const std::string& data) {
    HANDLE h = CreateFileW(path.c_str(), GENERIC_WRITE, 0, nullptr, CREATE_ALWAYS, FILE_ATTRIBUTE_NORMAL, nullptr);
    if (h == INVALID_HANDLE_VALUE) return false;
    DWORD written = 0;
    BOOL ok = WriteFile(h, data.data(), (DWORD)data.size(), &written, nullptr);
    CloseHandle(h);
    return ok && written == data.size();
}

struct ActiveSession {
    std::atomic<bool> stopRequested{false};
    HANDLE hStdinWrite = nullptr;
    HANDLE hJob = nullptr;
    HANDLE hProcess = nullptr;
    CRITICAL_SECTION cs;

    ActiveSession() { InitializeCriticalSection(&cs); }
    ~ActiveSession() {
        stop();
        DeleteCriticalSection(&cs);
    }

    void sendLine(const std::string& line) {
        EnterCriticalSection(&cs);
        if (hStdinWrite && hStdinWrite != INVALID_HANDLE_VALUE) {
            std::string data = line + "\n";
            DWORD written = 0;
            WriteFile(hStdinWrite, data.data(), (DWORD)data.size(), &written, nullptr);
        }
        LeaveCriticalSection(&cs);
    }

    void stop() {
        stopRequested.store(true);
        EnterCriticalSection(&cs);
        if (hStdinWrite) { CloseHandle(hStdinWrite); hStdinWrite = nullptr; }
        if (hJob) { TerminateJobObject(hJob, 1); CloseHandle(hJob); hJob = nullptr; }
        if (hProcess) { TerminateProcess(hProcess, 1); CloseHandle(hProcess); hProcess = nullptr; }
        LeaveCriticalSection(&cs);
    }
};

struct PipeReaderArgs {
    HANDLE hPipe;
    bool isError;
    ExecCallbacks cb;
};

inline DWORD WINAPI pipeReaderThread(LPVOID param) {
    PipeReaderArgs* a = (PipeReaderArgs*)param;
    char buf[4096];
    DWORD n = 0;
    while (ReadFile(a->hPipe, buf, sizeof(buf) - 1, &n, nullptr) && n > 0) {
        buf[n] = '\0';
        std::string chunk(buf, n);
        if (a->cb.onOutput) a->cb.onOutput(utf8ToWide(chunk), a->isError);
    }
    CloseHandle(a->hPipe);
    delete a;
    return 0;
}

inline int runCommandSync(const std::wstring& cmdLine, const std::wstring& workDir,
                          ActiveSession* session, const ExecCallbacks& cb) {
    SECURITY_ATTRIBUTES sa = { sizeof(sa), nullptr, TRUE };
    HANDLE inR = nullptr, inW = nullptr;
    HANDLE outR = nullptr, outW = nullptr;
    HANDLE errR = nullptr, errW = nullptr;
    CreatePipe(&inR, &inW, &sa, 0);
    CreatePipe(&outR, &outW, &sa, 0);
    CreatePipe(&errR, &errW, &sa, 0);
    SetHandleInformation(inW, HANDLE_FLAG_INHERIT, 0);
    SetHandleInformation(outR, HANDLE_FLAG_INHERIT, 0);
    SetHandleInformation(errR, HANDLE_FLAG_INHERIT, 0);

    STARTUPINFOW si = {};
    si.cb = sizeof(si);
    si.dwFlags = STARTF_USESTDHANDLES | STARTF_USESHOWWINDOW;
    si.wShowWindow = SW_HIDE;
    si.hStdInput = inR;
    si.hStdOutput = outW;
    si.hStdError = errW;

    PROCESS_INFORMATION pi = {};
    std::wstring mutableCmd = cmdLine;
    HANDLE job = CreateJobObjectW(nullptr, nullptr);
    if (job) {
        JOBOBJECT_EXTENDED_LIMIT_INFORMATION jeli = {};
        jeli.BasicLimitInformation.LimitFlags = JOB_OBJECT_LIMIT_KILL_ON_JOB_CLOSE;
        SetInformationJobObject(job, JobObjectExtendedLimitInformation, &jeli, sizeof(jeli));
    }

    BOOL ok = CreateProcessW(nullptr, &mutableCmd[0], nullptr, nullptr, TRUE,
                             CREATE_NO_WINDOW, nullptr, workDir.c_str(), &si, &pi);
    CloseHandle(inR);
    CloseHandle(outW);
    CloseHandle(errW);

    if (!ok) {
        CloseHandle(inW);
        CloseHandle(outR);
        CloseHandle(errR);
        if (job) CloseHandle(job);
        return -1;
    }

    if (job) AssignProcessToJobObject(job, pi.hProcess);
    if (session) {
        EnterCriticalSection(&session->cs);
        session->hStdinWrite = inW;
        session->hJob = job;
        session->hProcess = pi.hProcess;
        LeaveCriticalSection(&session->cs);
    }

    HANDLE tOut = CreateThread(nullptr, 0, pipeReaderThread, new PipeReaderArgs{ outR, false, cb }, 0, nullptr);
    HANDLE tErr = CreateThread(nullptr, 0, pipeReaderThread, new PipeReaderArgs{ errR, true, cb }, 0, nullptr);

    WaitForSingleObject(pi.hProcess, INFINITE);
    DWORD exitCode = 0;
    GetExitCodeProcess(pi.hProcess, &exitCode);

    if (tOut) { WaitForSingleObject(tOut, 2000); CloseHandle(tOut); }
    if (tErr) { WaitForSingleObject(tErr, 2000); CloseHandle(tErr); }

    if (session) {
        EnterCriticalSection(&session->cs);
        if (session->hStdinWrite == inW) { CloseHandle(inW); session->hStdinWrite = nullptr; }
        if (session->hJob == job && job) { CloseHandle(job); session->hJob = nullptr; }
        if (session->hProcess == pi.hProcess) { CloseHandle(pi.hProcess); session->hProcess = nullptr; }
        LeaveCriticalSection(&session->cs);
    } else {
        CloseHandle(inW);
        if (job) CloseHandle(job);
        CloseHandle(pi.hProcess);
    }
    CloseHandle(pi.hThread);
    return (int)exitCode;
}

inline bool canRunLocally(const LanguageSpec& lang) {
    switch (lang.id) {
        case LangId::HTML:
        case LangId::JSON: return true;
        case LangId::C: return toolExists(L"gcc.exe") || toolExists(L"clang.exe");
        case LangId::CPP: return toolExists(L"g++.exe") || toolExists(L"clang++.exe");
        case LangId::PYTHON: return toolExists(L"python.exe") || toolExists(L"py.exe") || toolExists(L"python3.exe");
        case LangId::JAVASCRIPT: return toolExists(L"node.exe");
        case LangId::JAVA: return toolExists(L"javac.exe") && toolExists(L"java.exe");
        case LangId::GO: return toolExists(L"go.exe");
        case LangId::RUST: return toolExists(L"rustc.exe");
        case LangId::SQL: return toolExists(L"sqlite3.exe");
        case LangId::BASH: return toolExists(L"bash.exe");
        default: return false;
    }
}

inline bool runOnlineWandbox(const LanguageSpec& lang, const std::string& code,
                             const std::string& stdinText, ActiveSession* session,
                             const ExecCallbacks& cb) {
    DWORD t0 = GetTickCount();
    const char* compiler = lang.wandbox;
    if (!compiler) {
        if (cb.onOutput) cb.onOutput(L"This language runs locally.\r\n", true);
        if (cb.onDone) cb.onDone(L"Local", 0);
        return false;
    }

    std::string payload = "{\"compiler\":\"" + jsonEscape(compiler) +
                          "\",\"code\":\"" + jsonEscape(code) +
                          "\",\"stdin\":\"" + jsonEscape(stdinText) +
                          "\",\"save\":false}";

    HINTERNET hSess = WinHttpOpen(L"DayCoderDesktop/3.2", WINHTTP_ACCESS_TYPE_DEFAULT_PROXY,
                                  WINHTTP_NO_PROXY_NAME, WINHTTP_NO_PROXY_BYPASS, 0);
    if (!hSess) {
        if (cb.onOutput) cb.onOutput(L"Failed to initialize HTTPS client (WinHTTP).\r\n", true);
        if (cb.onDone) cb.onDone(L"Online Error", GetTickCount() - t0);
        return false;
    }

    WinHttpSetTimeouts(hSess, 8000, 10000, 15000, 25000);
    HINTERNET hConn = WinHttpConnect(hSess, L"wandbox.org", INTERNET_DEFAULT_HTTPS_PORT, 0);
    HINTERNET hReq = hConn ? WinHttpOpenRequest(hConn, L"POST", L"/api/compile.json",
                                                nullptr, WINHTTP_NO_REFERER,
                                                WINHTTP_DEFAULT_ACCEPT_TYPES,
                                                WINHTTP_FLAG_SECURE) : nullptr;
    std::string resp;
    DWORD status = 0;
    bool ok = false;
    if (hReq) {
        const wchar_t* hdr = L"Content-Type: application/json; charset=UTF-8\r\n";
        ok = WinHttpSendRequest(hReq, hdr, (DWORD)-1L, (LPVOID)payload.data(),
                                (DWORD)payload.size(), (DWORD)payload.size(), 0)
             && WinHttpReceiveResponse(hReq, nullptr);
        if (ok) {
            DWORD sz = sizeof(status);
            WinHttpQueryHeaders(hReq, WINHTTP_QUERY_STATUS_CODE | WINHTTP_QUERY_FLAG_NUMBER,
                                WINHTTP_HEADER_NAME_BY_INDEX, &status, &sz, WINHTTP_NO_HEADER_INDEX);
            DWORD avail = 0;
            while (!session->stopRequested.load() && WinHttpQueryDataAvailable(hReq, &avail) && avail > 0) {
                std::string chunk(avail, '\0');
                DWORD read = 0;
                if (WinHttpReadData(hReq, &chunk[0], avail, &read) && read > 0) {
                    resp.append(chunk.data(), read);
                } else break;
            }
        }
    }
    if (hReq) WinHttpCloseHandle(hReq);
    if (hConn) WinHttpCloseHandle(hConn);
    WinHttpCloseHandle(hSess);

    if (session->stopRequested.load()) return false;

    if (!ok || status < 200 || status >= 300) {
        if (cb.onOutput) {
            cb.onOutput(L"Online compiler unreachable (check internet connection or install a local compiler like GCC/Python).\r\n", true);
        }
        if (cb.onDone) cb.onDone(L"Online (failed)", GetTickCount() - t0);
        return false;
    }

    std::string compOut = jsonGetString(resp, "compiler_output");
    std::string compErr = jsonGetString(resp, "compiler_error");
    std::string progOut = jsonGetString(resp, "program_output");
    std::string progErr = jsonGetString(resp, "program_error");
    std::string exitSt = jsonGetString(resp, "status");

    if (!progOut.empty() && cb.onOutput) cb.onOutput(utf8ToWide(progOut), false);
    else if (!compOut.empty() && cb.onOutput) cb.onOutput(utf8ToWide(compOut), false);

    if (!compErr.empty() && cb.onOutput) cb.onOutput(utf8ToWide(compErr + "\n"), true);
    if (!progErr.empty() && cb.onOutput) cb.onOutput(utf8ToWide(progErr + "\n"), true);

    if (progOut.empty() && compOut.empty() && compErr.empty() && progErr.empty() && cb.onOutput) {
        cb.onOutput(utf8ToWide("(No output — exit code " + (exitSt.empty() ? "0" : exitSt) + ")\r\n"), false);
    }

    if (cb.onDone) cb.onDone(L"Online · " + utf8ToWide(compiler), GetTickCount() - t0);
    return true;
}

inline void executeCode(const LanguageSpec& lang, const std::string& code,
                        const std::string& stdinText, RunMode mode,
                        ActiveSession* session, const ExecCallbacks& cb) {
    DWORD t0 = GetTickCount();
    std::wstring tmpDir = makeTempDir();

    if (lang.id == LangId::HTML) {
        std::wstring htmlPath = tmpDir + L"preview.html";
        writeUtf8File(htmlPath, code);
        ShellExecuteW(nullptr, L"open", htmlPath.c_str(), nullptr, nullptr, SW_SHOWNORMAL);
        if (cb.onOutput) cb.onOutput(L"Opened live HTML preview in your default browser.\r\n", false);
        if (cb.onDone) cb.onDone(L"Local Preview", GetTickCount() - t0);
        return;
    }

    if (lang.id == LangId::JSON) {
        std::wstring w = formatCodeBrace(utf8ToWide(code), lang);
        if (cb.onOutput) cb.onOutput(L"Formatted JSON:\r\n" + w + L"\r\n", false);
        if (cb.onDone) cb.onDone(L"Local JSON", GetTickCount() - t0);
        return;
    }

    bool useLocal = (mode == RunMode::LOCAL) || (mode == RunMode::AUTO && canRunLocally(lang));
    if (!useLocal) {
        runOnlineWandbox(lang, code, stdinText, session, cb);
        return;
    }

    if (!canRunLocally(lang)) {
        if (cb.onOutput) {
            cb.onOutput(L"No local compiler found on PATH for " + std::wstring(lang.label) +
                        L". Switch mode to Auto or Online to run with zero setup!\r\n", true);
        }
        if (cb.onDone) cb.onDone(L"Local (missing)", GetTickCount() - t0);
        return;
    }

    if (lang.id == LangId::C) {
        std::wstring src = tmpDir + L"main.c";
        std::wstring exe = tmpDir + L"prog.exe";
        writeUtf8File(src, code);
        std::wstring cc = toolExists(L"gcc.exe") ? L"gcc.exe" : L"clang.exe";
        int rc = runCommandSync(cc + L" \"" + src + L"\" -O2 -o \"" + exe + L"\"", tmpDir, session, cb);
        if (rc == 0 && !session->stopRequested.load()) {
            runCommandSync(L"\"" + exe + L"\"", tmpDir, session, cb);
        }
        if (cb.onDone) cb.onDone(L"Local · " + cc, GetTickCount() - t0);
    } else if (lang.id == LangId::CPP) {
        std::wstring src = tmpDir + L"main.cpp";
        std::wstring exe = tmpDir + L"prog.exe";
        writeUtf8File(src, code);
        std::wstring cxx = toolExists(L"g++.exe") ? L"g++.exe" : L"clang++.exe";
        int rc = runCommandSync(cxx + L" \"" + src + L"\" -std=c++17 -O2 -o \"" + exe + L"\"", tmpDir, session, cb);
        if (rc == 0 && !session->stopRequested.load()) {
            runCommandSync(L"\"" + exe + L"\"", tmpDir, session, cb);
        }
        if (cb.onDone) cb.onDone(L"Local · " + cxx, GetTickCount() - t0);
    } else if (lang.id == LangId::PYTHON) {
        std::wstring src = tmpDir + L"script.py";
        writeUtf8File(src, code);
        std::wstring py = toolExists(L"python.exe") ? L"python.exe" : (toolExists(L"py.exe") ? L"py.exe" : L"python3.exe");
        runCommandSync(py + L" -u \"" + src + L"\"", tmpDir, session, cb);
        if (cb.onDone) cb.onDone(L"Local · " + py, GetTickCount() - t0);
    } else if (lang.id == LangId::JAVASCRIPT) {
        std::wstring src = tmpDir + L"app.js";
        writeUtf8File(src, code);
        runCommandSync(L"node.exe \"" + src + L"\"", tmpDir, session, cb);
        if (cb.onDone) cb.onDone(L"Local · Node.js", GetTickCount() - t0);
    } else if (lang.id == LangId::JAVA) {
        std::wstring src = tmpDir + L"Main.java";
        writeUtf8File(src, code);
        int rc = runCommandSync(L"javac.exe \"" + src + L"\"", tmpDir, session, cb);
        if (rc == 0 && !session->stopRequested.load()) {
            runCommandSync(L"java.exe -cp \"" + tmpDir + L"\" Main", tmpDir, session, cb);
        }
        if (cb.onDone) cb.onDone(L"Local · OpenJDK", GetTickCount() - t0);
    } else if (lang.id == LangId::GO) {
        std::wstring src = tmpDir + L"main.go";
        writeUtf8File(src, code);
        runCommandSync(L"go.exe run \"" + src + L"\"", tmpDir, session, cb);
        if (cb.onDone) cb.onDone(L"Local · Go", GetTickCount() - t0);
    } else if (lang.id == LangId::RUST) {
        std::wstring src = tmpDir + L"main.rs";
        std::wstring exe = tmpDir + L"prog.exe";
        writeUtf8File(src, code);
        int rc = runCommandSync(L"rustc.exe \"" + src + L"\" -o \"" + exe + L"\"", tmpDir, session, cb);
        if (rc == 0 && !session->stopRequested.load()) {
            runCommandSync(L"\"" + exe + L"\"", tmpDir, session, cb);
        }
        if (cb.onDone) cb.onDone(L"Local · Rust", GetTickCount() - t0);
    } else if (lang.id == LangId::SQL) {
        std::wstring src = tmpDir + L"query.sql";
        writeUtf8File(src, code);
        runCommandSync(L"sqlite3.exe -header -column :memory: \".read " + src + L"\"", tmpDir, session, cb);
        if (cb.onDone) cb.onDone(L"Local · SQLite", GetTickCount() - t0);
    } else if (lang.id == LangId::BASH) {
        std::wstring src = tmpDir + L"script.sh";
        writeUtf8File(src, code);
        runCommandSync(L"bash.exe \"" + src + L"\"", tmpDir, session, cb);
        if (cb.onDone) cb.onDone(L"Local · Bash", GetTickCount() - t0);
    }
}

} // namespace Runner
