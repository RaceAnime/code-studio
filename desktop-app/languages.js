const LANGUAGES = [
  {
    id: 'c', label: 'C', ext: 'c', monaco: 'c', accent: '#38BDF8',
    defaultFile: 'main.c', wandbox: 'gcc-13.2.0-c', wandboxFallback: 'gcc-head-c',
    godbolt: { lang: 'c', id: 'cg141' }, bundled: 'gcc',
    template: `#include <stdio.h>

int main() {
    int n;
    printf("Hello from Day Coder (Full GCC C)!\\n");
    printf("Enter a number: ");
    if (scanf("%d", &n) == 1) {
        for (int i = 1; i <= n; i++) {
            printf("%d^2 = %d\\n", i, i * i);
        }
    }
    return 0;
}
`
  },
  {
    id: 'cpp', label: 'C++', ext: 'cpp', monaco: 'cpp', accent: '#60A5FA',
    defaultFile: 'main.cpp', wandbox: 'gcc-13.2.0', wandboxFallback: 'gcc-head',
    godbolt: { lang: 'c++', id: 'g141' }, bundled: 'gpp',
    template: `#include <iostream>
using namespace std;

int fact(int n) {
    if (n <= 1) return 1;
    return n * fact(n - 1);
}

int main() {
    cout << "Hello from C++!" << endl;
    cout << "5! = " << fact(5) << endl;
    return 0;
}
`
  },
  {
    id: 'python', label: 'Python', ext: 'py', monaco: 'python', accent: '#22D3EE',
    defaultFile: 'hello.py', wandbox: 'cpython-3.13.18', wandboxFallback: 'cpython-head',
    godbolt: { lang: 'python', id: 'python313' }, bundled: 'python',
    template: `import math

name = input("Enter your name: ")
print(f"Hello, {name}! Welcome to Day Coder.")

nums = [i * i for i in range(1, 7)]
print("Squares:", nums)
print("sqrt(144) =", math.sqrt(144))
`
  },
  {
    id: 'javascript', label: 'JavaScript', ext: 'js', monaco: 'javascript', accent: '#FBBF24',
    defaultFile: 'app.js', wandbox: 'nodejs-20.17.0', wandboxFallback: 'nodejs-18.20.4', bundled: 'node',
    template: `const greet = (name) => \`Hello, \${name}!\`;
console.log(greet("Day Coder"));

const sq = [1, 2, 3, 4, 5].map(x => x * x);
console.log("Squares:", sq);
console.log("Sum:", sq.reduce((a, b) => a + b, 0));
`
  },
  {
    id: 'java', label: 'Java', ext: 'java', monaco: 'java', accent: '#F97316',
    defaultFile: 'Main.java', wandbox: 'openjdk-jdk-21+35', wandboxFallback: 'openjdk-jdk-22+36',
    godbolt: { lang: 'java', id: 'java2102' }, bundled: null,
    template: `public class Main {
    static int fib(int n) {
        if (n <= 1) return n;
        return fib(n - 1) + fib(n - 2);
    }

    public static void main(String[] args) {
        System.out.println("Hello from Java!");
        for (int i = 0; i < 8; i++) {
            System.out.print(fib(i) + " ");
        }
        System.out.println();
    }
}
`
  },
  {
    id: 'html', label: 'HTML', ext: 'html', monaco: 'html', accent: '#FB7185',
    defaultFile: 'index.html', wandbox: null, bundled: 'preview',
    template: `<!DOCTYPE html>
<html>
<head>
  <meta charset="UTF-8">
  <style>
    body { font-family: system-ui, sans-serif; padding: 24px; background: #0c1926; color: #e2f1f8; }
    .card { background: #13283a; border: 1px solid #22d3ee55; border-radius: 16px; padding: 20px; max-width: 440px; }
    button { background: #22d3ee; color: #04222b; border: 0; padding: 10px 18px; border-radius: 10px; font-weight: bold; cursor: pointer; }
  </style>
</head>
<body>
  <div class="card">
    <h2>Day Coder Live Preview</h2>
    <p id="msg">Click the button to test live JS inside the IDE.</p>
    <button onclick="document.getElementById('msg').textContent = 'Clicked at ' + new Date().toLocaleTimeString()">Click Me</button>
  </div>
</body>
</html>
`
  },
  {
    id: 'sql', label: 'SQL', ext: 'sql', monaco: 'sql', accent: '#2DD4BF',
    defaultFile: 'query.sql', wandbox: 'sqlite-3.46.1', wandboxFallback: 'sqlite-3.35.5', bundled: 'sqlite',
    template: `CREATE TABLE students (id INTEGER PRIMARY KEY, name TEXT, score INT);
INSERT INTO students VALUES (1, 'Aarav', 92);
INSERT INTO students VALUES (2, 'Diya', 87);
INSERT INTO students VALUES (3, 'Kabir', 96);

SELECT name, score FROM students WHERE score >= 90 ORDER BY score DESC;
`
  },
  {
    id: 'go', label: 'Go', ext: 'go', monaco: 'go', accent: '#06B6D4',
    defaultFile: 'main.go', wandbox: 'go-1.24.13', wandboxFallback: 'go-1.23.12', bundled: null,
    template: `package main

import "fmt"

func main() {
    fmt.Println("Hello from Go!")
    for i := 1; i <= 5; i++ {
        fmt.Printf("%d^2 = %d\\n", i, i*i)
    }
}
`
  },
  {
    id: 'rust', label: 'Rust', ext: 'rs', monaco: 'rust', accent: '#F59E0B',
    defaultFile: 'main.rs', wandbox: 'rust-1.99.1', wandboxFallback: 'rust-1.98.1',
    godbolt: { lang: 'rust', id: 'r1990' }, bundled: null,
    template: `fn main() {
    println!("Hello from Rust!");
    let sum: i32 = (1..=10).sum();
    println!("Sum 1..=10 = {}", sum);
}
`
  },
  {
    id: 'typescript', label: 'TypeScript', ext: 'ts', monaco: 'typescript', accent: '#3B82F6',
    defaultFile: 'app.ts', wandbox: 'typescript-5.6.2', bundled: null,
    template: `const add = (a: number, b: number): number => a + b;
console.log("7 + 35 =", add(7, 35));
`
  },
  {
    id: 'bash', label: 'Bash', ext: 'sh', monaco: 'shell', accent: '#10B981',
    defaultFile: 'script.sh', wandbox: 'bash', bundled: null,
    template: `#!/bin/bash
echo "Hello from Bash!"
for i in 1 2 3 4 5; do
  echo "Step $i"
done
`
  },
  {
    id: 'json', label: 'JSON', ext: 'json', monaco: 'json', accent: '#A78BFA',
    defaultFile: 'data.json', wandbox: null, bundled: 'json',
    template: `{
  "app": "Day Coder",
  "platform": "Windows x64 Desktop",
  "offlineRuntimes": ["C (TinyCC)", "Python 3.12", "Node.js", "SQLite3", "HTML/CSS/JS", "JSON"]
}
`
  }
];

function detectLangId(fileName) {
  const ext = (fileName || '').split('.').pop().toLowerCase();
  if (['cc', 'cxx', 'hpp', 'hh'].includes(ext)) return 'cpp';
  if (ext === 'h') return 'c';
  if (ext === 'htm') return 'html';
  if (['mjs', 'cjs'].includes(ext)) return 'javascript';
  if (ext === 'zsh') return 'bash';
  const match = LANGUAGES.find(l => l.ext === ext);
  return match ? match.id : 'python';
}

if (typeof module !== 'undefined') module.exports = { LANGUAGES, detectLangId };
