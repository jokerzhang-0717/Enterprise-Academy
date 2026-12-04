// 题干 / 选项里的代码识别与高亮。
// 目标：题面里出现代码时按代码块显示（等宽、缩进保留、语法着色），普通中文说明仍按段落显示。
// 零依赖实现，所有文本先转义再着色，v-html 不存在注入风险。

const CODE_LANG_RULES = [
  { lang: 'java', re: /\b(System\.out|public\s+static\s+void|String\[\]|extends\s+\w+|class\s+\w+\s*\{)/ },
  { lang: 'javascript', re: /\b(console\.log|function\s+\w+\s*\(|const\s+\w+\s*=|=>)/ },
  { lang: 'sql', re: /\b(SELECT|INSERT\s+INTO|UPDATE\s+\w+\s+SET|DELETE\s+FROM|FROM\s+\w+\s+WHERE)\b/i },
  { lang: 'python', re: /(^\s*def\s+\w+\s*\(|^\s*print\(|^\s*import\s+\w+)/m },
  { lang: 'html', re: /<\/?[a-z][\w-]*(\s[^>]*)?>/i },
  { lang: 'css', re: /[.#]?[\w-]+\s*\{[^{}]*:[^{}]*;[^{}]*\}/ },
  { lang: 'json', re: /^\s*[[{][\s\S]*[\]}]\s*$/ }
];

export const guessLang = (code) => {
  const found = CODE_LANG_RULES.find(rule => rule.re.test(code));
  return found ? found.lang : 'code';
};

const CJK_END = /[。？！，、；：]$/;

// 单行是否是代码：有分号/大括号结尾、明显缩进、赋值与比较运算、方法调用等
const isCodeLine = (line) => {
  const text = line.trim();
  if (!text) return false;
  if (CJK_END.test(text)) return false;
  if (/^\s{2,}\S/.test(line)) return true;
  if (/[;{}]\s*$/.test(text)) return true;
  if (/^(public|private|protected|static|final|class|interface|import|package|function|def|const|let|var|if|for|while|switch|return|SELECT|INSERT|UPDATE|DELETE)\b/.test(text)) return true;
  if (/(==|!=|=>|->|&&|\|\||\+\+|--|::)/.test(text)) return true;
  if (/^[\w.$]+\([^)]*\)\s*;?$/.test(text)) return true;
  if (/<[a-z][\w-]*(\s[^>]*)?>/i.test(text)) return true;
  return false;
};

export const looksLikeCode = (text) => {
  if (!text) return false;
  if (/```/.test(text)) return true;
  return String(text).split('\n').some(isCodeLine);
};

const escapeHtml = (value) => String(value)
  .replace(/&/g, '&amp;')
  .replace(/</g, '&lt;')
  .replace(/>/g, '&gt;')
  .replace(/"/g, '&quot;')
  .replace(/'/g, '&#39;');

const TOKEN_RE = /(\/\/[^\n]*|\/\*[\s\S]*?\*\/|#[^\n]*)|("(?:[^"\\\n]|\\.)*"|'(?:[^'\\\n]|\\.)*'|`(?:[^`\\]|\\.)*`)|\b(\d+(?:\.\d+)?)\b|\b(public|private|protected|static|final|abstract|class|interface|enum|extends|implements|new|return|if|else|for|while|do|switch|case|default|break|continue|try|catch|finally|throw|throws|void|int|long|double|float|boolean|char|byte|short|Integer|Long|Double|Boolean|String|System|Math|List|Map|HashMap|ArrayList|Optional|Object|Exception|RuntimeException|StringBuilder|Arrays|Collections|println|NULL|import|package|this|super|null|true|false|const|let|var|function|async|await|def|lambda|SELECT|INSERT|UPDATE|DELETE|FROM|WHERE|JOIN|GROUP|ORDER|BY|LIMIT|COUNT|SUM)\b/gi;

export const highlight = (code) => {
  let html = '';
  let last = 0;
  let match;
  TOKEN_RE.lastIndex = 0;
  while ((match = TOKEN_RE.exec(code)) !== null) {
    html += escapeHtml(code.slice(last, match.index));
    const [raw, comment, string, number, keyword] = match;
    const cls = comment ? 'tk-comment' : string ? 'tk-string' : number ? 'tk-number' : keyword ? 'tk-keyword' : '';
    html += cls ? `<span class="${cls}">${escapeHtml(raw)}</span>` : escapeHtml(raw);
    last = match.index + raw.length;
  }
  html += escapeHtml(code.slice(last));
  return html;
};

const inlineHtml = (text) => escapeHtml(text).replace(/`([^`]+)`/g, '<code class="code-inline">$1</code>');

// 把「一整行塞满的代码」按语句边界（; { }）展开成多行并补缩进，
// 这样不用横向拖动也能读，且换行永远落在语句边界而不是单词中间。
const reflowCode = (code) => {
  const source = String(code);
  let out = '';
  let depth = 0;
  let parens = 0;
  let inString = null;
  let escaped = false;
  let atLineStart = true;
  const indent = () => '  '.repeat(depth);

  for (let i = 0; i < source.length; i += 1) {
    const ch = source[i];
    if (inString) {
      out += ch;
      atLineStart = false;
      if (escaped) escaped = false;
      else if (ch === '\\') escaped = true;
      else if (ch === inString) inString = null;
      continue;
    }
    if (ch === '"' || ch === "'" || ch === '`') {
      inString = ch;
      out += ch;
      atLineStart = false;
      continue;
    }
    if (atLineStart && /\s/.test(ch)) continue; // 行首空白交给缩进处理
    if (ch === '(') { parens += 1; out += ch; atLineStart = false; continue; }
    if (ch === ')') { parens = Math.max(0, parens - 1); out += ch; atLineStart = false; continue; }
    if (ch === '}') {
      depth = Math.max(0, depth - 1);
      if (atLineStart) out = out.replace(/\n[ ]*$/, `\n${indent()}`);
      else out = `${out.replace(/[ \t]+$/, '')}\n${indent()}`;
      out += ch;
      atLineStart = false;
      continue;
    }
    if (ch === '{') {
      out += ch;
      depth += 1;
      out += `\n${indent()}`;
      atLineStart = true;
      continue;
    }
    if (ch === ';' && parens === 0) {
      out += ch;
      out += `\n${indent()}`;
      atLineStart = true;
      continue;
    }
    out += ch;
    atLineStart = false;
  }
  return out
    .split('\n')
    .map(line => line.replace(/\s+$/, ''))
    .join('\n')
    .trim();
};

// 单行超过这个长度才重排：短代码保持原样，避免打乱作者手写的排版
const REFLOW_THRESHOLD = 96;

const prepareCode = (code) => {
  const text = String(code);
  const lines = text.split('\n');
  const singleLine = lines.length === 1 && text.length > REFLOW_THRESHOLD;
  const longLines = lines.length > 1 && lines.every(line => line.length > 0);
  if (singleLine) return reflowCode(text);
  if (longLines && lines.some(line => line.length > REFLOW_THRESHOLD && line.includes(';'))) {
    // 多行块里某一两行太长：只重排那条长行，其余行保持作者排版
    return lines
      .map(line => (line.length > REFLOW_THRESHOLD ? reflowCode(line) : line))
      .join('\n');
  }
  return text;
};

// 中文与中文标点（全角括号、问号、顿号等）都算“非代码”
const HAS_CJK = /[\u3000-\u303f\u4e00-\u9fff\uff00-\uffef]/;
const CODE_MARK = /[;{}()=<>[\]]/;
// 片段够长且带代码符号，才算“真代码”，避免把单个英文单词当代码
const isCodeish = (str) => {
  const text = String(str).trim();
  return text.length >= 6 && CODE_MARK.test(text) && !HAS_CJK.test(text);
};

// 一行里既有中文说明又有代码时拆成两段，例如
// “以下代码编译运行的结果是？ String s = null; try { … }” → [说明, 代码]
const splitMixedLine = (line) => {
  const text = line.trim();
  if (!text) return [];
  if (!HAS_CJK.test(text)) return [{ type: isCodeLine(text) ? 'code' : 'text', text }];

  // 代码在前、说明在后
  const firstCjk = text.search(HAS_CJK);
  if (firstCjk > 0) {
    const head = text.slice(0, firstCjk).trim();
    const tail = text.slice(firstCjk).trim();
    if (isCodeish(head)) {
      const parts = [{ type: 'code', text: head }];
      if (tail) parts.push(...splitMixedLine(tail));
      return parts;
    }
  }

  // 说明在前、代码在后：找到第一个“后面再没有中文”的位置
  let splitAt = -1;
  for (let i = 1; i < text.length; i += 1) {
    const tail = text.slice(i);
    if (HAS_CJK.test(tail)) continue;
    splitAt = i;
    break;
  }
  if (splitAt > 0) {
    const head = text.slice(0, splitAt).trim();
    const tail = text.slice(splitAt).trim();
    if (isCodeish(tail)) {
      const parts = [];
      if (head) parts.push({ type: 'text', text: head });
      parts.push({ type: 'code', text: tail });
      return parts;
    }
  }

  return [{ type: isCodeLine(text) ? 'code' : 'text', text }];
};

// 把一段题面拆成 [{ type: 'text' | 'code', text, html, lang }]
export const splitCodeSegments = (raw) => {
  const text = String(raw || '').replace(/\r\n?/g, '\n');
  if (!text.trim()) return [];

  // 1) 显式代码围栏优先
  if (text.includes('```')) {
    const segments = [];
    const parts = text.split(/```/);
    parts.forEach((part, index) => {
      if (index % 2 === 1) {
        const lines = part.split('\n');
        const langTag = (lines[0] || '').trim();
        const body = /^[a-z+#]+$/i.test(langTag) ? lines.slice(1).join('\n') : part;
        if (body.trim()) {
          const shaped = prepareCode(body.replace(/\n+$/, ''));
          segments.push({ type: 'code', text: shaped, html: highlight(shaped), lang: langTag || 'code' });
        }
      } else if (part.trim()) {
        segments.push({ type: 'text', text: part.trim(), html: inlineHtml(part.trim()) });
      }
    });
    return segments;
  }

  // 2) 按行自动分块：先把每行拆成「说明 / 代码」片段，再把相邻同类型片段合并
  const lines = text.split('\n');
  const segments = [];
  const parts = [];
  let buffer = [];
  let bufferIsCode = false;
  const flush = () => {
    const body = buffer.join('\n').replace(/^\n+|\n+$/g, '');
    if (body.trim()) {
      if (bufferIsCode) {
        const shaped = prepareCode(body);
        segments.push({ type: 'code', text: shaped, html: highlight(shaped), lang: guessLang(shaped) });
      } else {
        segments.push({ type: 'text', text: body, html: inlineHtml(body) });
      }
    }
    buffer = [];
  };

  lines.forEach((line) => {
    parts.push(...splitMixedLine(line));
  });

  // 相邻同类型片段合并：多行代码合成一个块，多行说明合成一段
  parts.forEach((part) => {
    const isCode = part.type === 'code';
    if (buffer.length && isCode !== bufferIsCode) flush();
    bufferIsCode = isCode;
    buffer.push(part.text);
  });
  flush();
  return segments;
};