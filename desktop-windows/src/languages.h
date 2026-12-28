#pragma once
#include <string>
#include <vector>
#include <algorithm>
#include <cctype>

enum class LangId {
    C, CPP, JAVA, PYTHON, JAVASCRIPT, HTML, SQL, GO, RUST, TYPESCRIPT, BASH, JSON
};

enum class RunMode {
    AUTO = 0,
    LOCAL = 1,
    ONLINE = 2
};

struct LanguageSpec {
    LangId id;
    const wchar_t* label;
    const wchar_t* ext;
    const char* wandbox;
    const char* wandboxFallback;
    const wchar_t* commentPrefix;
    COLORREF accent;
    const char* defaultFile;
    const char* tmpl;
    std::vector<std::string> keywords;
    std::vector<std::string> types;
};

inline std::vector<LanguageSpec> buildLanguages() {
    return {
        { LangId::C, L"C", L"c", "gcc-13.2.0-c", "gcc-head-c", L"//", RGB(56,189,248), "main.c",
          "#include <stdio.h>\n\nint main() {\n    printf(\"Hello from Day Coder (C)!\\n\");\n    for (int i = 1; i <= 5; i++) {\n        printf(\"%d^2 = %d\\n\", i, i * i);\n    }\n    return 0;\n}\n",
          {"auto","break","case","const","continue","default","do","else","enum","extern","for","goto","if","inline","register","restrict","return","sizeof","static","struct","switch","typedef","union","volatile","while","NULL"},
          {"int","float","double","char","void","long","short","unsigned","signed","size_t","uint8_t","uint16_t","uint32_t","uint64_t","int32_t","int64_t","bool","FILE"} },

        { LangId::CPP, L"C++", L"cpp", "gcc-13.2.0", "gcc-head", L"//", RGB(96,165,250), "main.cpp",
          "#include <iostream>\nusing namespace std;\n\nint fact(int n) {\n    if (n <= 1) return 1;\n    return n * fact(n - 1);\n}\n\nint main() {\n    cout << \"Hello from C++!\" << endl;\n    cout << \"5! = \" << fact(5) << endl;\n    return 0;\n}\n",
          {"alignas","alignof","auto","break","case","catch","class","const","constexpr","continue","default","delete","do","else","enum","explicit","extern","false","for","friend","goto","if","inline","namespace","new","noexcept","nullptr","operator","override","private","protected","public","return","sizeof","static","struct","switch","template","this","throw","true","try","typedef","typename","using","virtual","volatile","while","cout","cin","cerr","endl","std"},
          {"int","float","double","char","void","bool","long","short","unsigned","signed","size_t","string","vector","map","unordered_map","set","pair","queue","stack","array"} },

        { LangId::JAVA, L"Java", L"java", "openjdk-jdk-21+35", "openjdk-jdk-22+36", L"//", RGB(249,115,22), "Main.java",
          "public class Main {\n    static int fib(int n) {\n        if (n <= 1) return n;\n        return fib(n - 1) + fib(n - 2);\n    }\n\n    public static void main(String[] args) {\n        System.out.println(\"Hello from Java!\");\n        for (int i = 0; i < 8; i++) {\n            System.out.print(fib(i) + \" \");\n        }\n        System.out.println();\n    }\n}\n",
          {"abstract","assert","break","case","catch","class","continue","default","do","else","enum","extends","final","finally","for","if","implements","import","instanceof","interface","native","new","null","package","private","protected","public","return","static","super","switch","synchronized","this","throw","throws","transient","true","false","try","volatile","while","var"},
          {"int","long","double","float","boolean","char","byte","short","void","String","Integer","Long","Double","Boolean","Object","List","ArrayList","Map","HashMap","Set","HashSet","Scanner","System","Math"} },

        { LangId::PYTHON, L"Python", L"py", "cpython-3.13.18", "cpython-head", L"#", RGB(34,211,238), "hello.py",
          "import math\n\ndef fib(n):\n    if n <= 1:\n        return n\n    return fib(n - 1) + fib(n - 2)\n\nnums = [fib(i) for i in range(10)]\nprint(\"Fibonacci:\", nums)\nprint(\"sqrt(144) =\", math.sqrt(144))\n",
          {"False","None","True","and","as","assert","async","await","break","class","continue","def","del","elif","else","except","finally","for","from","global","if","import","in","is","lambda","nonlocal","not","or","pass","raise","return","try","while","with","yield","self","match","case"},
          {"int","float","str","bool","list","dict","set","tuple","bytes","object","Exception"} },

        { LangId::JAVASCRIPT, L"JS", L"js", "nodejs-20.17.0", "nodejs-18.20.4", L"//", RGB(251,191,36), "app.js",
          "const greet = (name) => `Hello, ${name}!`;\nconsole.log(greet(\"Day Coder\"));\n\nconst sq = [1, 2, 3, 4, 5].map(x => x * x);\nconsole.log(\"Squares:\", sq);\nconsole.log(\"Sum:\", sq.reduce((a, b) => a + b, 0));\n",
          {"async","await","break","case","catch","class","const","continue","debugger","default","delete","do","else","export","extends","false","finally","for","function","if","import","in","instanceof","let","new","null","of","return","static","super","switch","this","throw","true","try","typeof","undefined","var","void","while","yield"},
          {"Array","Object","String","Number","Boolean","Promise","Map","Set","Date","Math","JSON","console"} },

        { LangId::HTML, L"HTML", L"html", nullptr, nullptr, L"<!--", RGB(251,113,133), "index.html",
          "<!DOCTYPE html>\n<html>\n<head>\n  <meta charset=\"UTF-8\">\n  <style>\n    body { font-family: sans-serif; padding: 24px; background: #0c1926; color: #e2f1f8; }\n    .card { background: #13283a; border: 1px solid #22d3ee44; border-radius: 16px; padding: 20px; }\n    button { background: #22d3ee; color: #04222b; border: 0; padding: 10px 16px; border-radius: 10px; font-weight: bold; cursor: pointer; }\n  </style>\n</head>\n<body>\n  <div class=\"card\">\n    <h2>Day Coder Live Preview</h2>\n    <p id=\"msg\">Click the button to test JS.</p>\n    <button onclick=\"document.getElementById('msg').textContent='Clicked at '+new Date().toLocaleTimeString()\">Click Me</button>\n  </div>\n</body>\n</html>\n",
          {}, {} },

        { LangId::SQL, L"SQL", L"sql", "sqlite-3.46.1", "sqlite-3.35.5", L"--", RGB(45,212,191), "query.sql",
          "CREATE TABLE students (id INTEGER PRIMARY KEY, name TEXT, score INT);\nINSERT INTO students VALUES (1, 'Aarav', 92);\nINSERT INTO students VALUES (2, 'Diya', 87);\nINSERT INTO students VALUES (3, 'Kabir', 96);\n\nSELECT name, score FROM students WHERE score >= 90 ORDER BY score DESC;\n",
          {"SELECT","FROM","WHERE","INSERT","INTO","VALUES","UPDATE","SET","DELETE","CREATE","TABLE","DROP","ALTER","PRIMARY","KEY","FOREIGN","REFERENCES","NOT","NULL","AND","OR","ORDER","BY","ASC","DESC","GROUP","HAVING","LIMIT","OFFSET","JOIN","LEFT","RIGHT","INNER","ON","AS","DISTINCT","UNION","IN","IS","CASE","WHEN","THEN","ELSE","END","PRAGMA","WITH"},
          {"INTEGER","INT","TEXT","REAL","BLOB","NUMERIC","VARCHAR","CHAR","BOOLEAN","DATE","COUNT","SUM","AVG","MIN","MAX"} },

        { LangId::GO, L"Go", L"go", "go-1.24.13", "go-1.23.12", L"//", RGB(6,182,212), "main.go",
          "package main\n\nimport \"fmt\"\n\nfunc main() {\n    fmt.Println(\"Hello from Go!\")\n    for i := 1; i <= 5; i++ {\n        fmt.Printf(\"%d^2 = %d\\n\", i, i*i)\n    }\n}\n",
          {"break","case","chan","const","continue","default","defer","else","fallthrough","false","for","func","go","goto","if","import","interface","map","nil","package","range","return","select","struct","switch","true","type","var"},
          {"int","int8","int16","int32","int64","uint","float32","float64","string","bool","byte","rune","error"} },

        { LangId::RUST, L"Rust", L"rs", "rust-1.99.1", "rust-1.98.1", L"//", RGB(245,158,11), "main.rs",
          "fn main() {\n    println!(\"Hello from Rust!\");\n    let sum: i32 = (1..=10).sum();\n    println!(\"Sum 1..=10 = {}\", sum);\n}\n",
          {"as","async","await","break","const","continue","crate","dyn","else","enum","extern","false","fn","for","if","impl","in","let","loop","match","mod","move","mut","pub","ref","return","self","Self","static","struct","super","trait","true","type","unsafe","use","where","while"},
          {"i8","i16","i32","i64","isize","u8","u16","u32","u64","usize","f32","f64","bool","char","str","String","Vec","Option","Result","Some","None","Ok","Err"} },

        { LangId::TYPESCRIPT, L"TS", L"ts", "typescript-5.6.2", nullptr, L"//", RGB(59,130,246), "app.ts",
          "const add = (a: number, b: number): number => a + b;\nconsole.log(\"7 + 35 =\", add(7, 35));\n",
          {"abstract","as","async","await","break","case","catch","class","const","continue","declare","default","do","else","enum","export","extends","false","finally","for","from","function","if","implements","import","in","interface","let","namespace","new","null","of","private","protected","public","readonly","return","static","super","switch","this","throw","true","try","type","typeof","undefined","var","while","yield"},
          {"number","string","boolean","any","void","never","unknown","object","Promise","Array","Record"} },

        { LangId::BASH, L"Bash", L"sh", "bash", nullptr, L"#", RGB(16,185,129), "script.sh",
          "#!/bin/bash\necho \"Hello from Bash!\"\nfor i in 1 2 3 4 5; do\n  echo \"Step $i\"\ndone\n",
          {"if","then","elif","else","fi","for","in","do","done","while","until","case","esac","function","return","exit","export","local","echo","printf","read","cd","ls","grep","sed","awk","cat","true","false"},
          {} },

        { LangId::JSON, L"JSON", L"json", nullptr, nullptr, L"", RGB(167,139,250), "data.json",
          "{\n  \"app\": \"Day Coder\",\n  \"platform\": \"Windows x64\",\n  \"languages\": 12\n}\n",
          {"true","false","null"}, {} }
    };
}

inline int detectLangIndex(const std::vector<LanguageSpec>& langs, const std::wstring& path) {
    auto dot = path.find_last_of(L'.');
    if (dot == std::wstring::npos) return 0;
    std::wstring ext = path.substr(dot + 1);
    std::transform(ext.begin(), ext.end(), ext.begin(), [](wchar_t c){ return (wchar_t)towlower(c); });
    if (ext == L"cc" || ext == L"cxx" || ext == L"hpp" || ext == L"h") return 1;
    if (ext == L"htm") return 5;
    if (ext == L"mjs" || ext == L"cjs") return 4;
    for (size_t i = 0; i < langs.size(); i++) {
        if (ext == langs[i].ext) return (int)i;
    }
    return 3; // Python fallback
}

inline bool wordInList(const std::vector<std::string>& list, const std::string& w, bool caseInsensitive) {
    if (!caseInsensitive) {
        return std::find(list.begin(), list.end(), w) != list.end();
    }
    std::string up = w;
    std::transform(up.begin(), up.end(), up.begin(), [](unsigned char c){ return (char)std::toupper(c); });
    return std::find(list.begin(), list.end(), up) != list.end();
}
