# Word 文档比较功能 — 技术文档

> **版本**: 1.1.0  
> **日期**: 2026-04-09  
> **状态**: 已上线  
> **关键文件**: `frontend/src/views/Compare.vue`

---

## 一、功能概述

纯前端实现的 Word 文档比较功能，支持两个 `.docx` 文件的差异对比，提供四种查看模式：

| 模式 | 说明 | 核心库 |
|------|------|--------|
| 修订标记 | 保留原始 Word 样式，红色删除线/绿色新增标注差异 | docx-preview + htmldiff-js |
| 原始样式 | 高保真渲染原始文档（仅 doc1，无 diff） | docx-preview (breakPages) |
| 左右对比 | 双栏并排显示文本差异 | diff + diff2html |
| 逐行对比 | 单栏逐行显示文本差异 | diff + diff2html |

---

## 二、系统架构

### 2.1 技术栈

```
前端依赖:
├── docx-preview v0.3.7   # DOCX → HTML 高保真渲染（保留原始样式）
├── mammoth.js             # DOCX → 纯文本提取（用于文本 diff）
├── htmldiff-js            # HTML 级别差异比较（生成 <ins>/<del> 标签）
├── diff                   # 文本差异算法（diffArrays, diffWordsWithSpace, createPatch）
└── diff2html              # 统一 diff → HTML 渲染（side-by-side / line-by-line）
```

### 2.2 数据流

```
┌─────────────────────────────────────────────────────────┐
│                     Compare.vue                          │
├─────────────────────────────────────────────────────────┤
│                                                          │
│  1. fetchDocBuffer(id1, id2)                             │
│     ↓ 下载两个 DOCX 的 ArrayBuffer                       │
│                                                          │
│  2. renderDocx(buf)  ← docx-preview (breakPages:true)   │
│     ↓ 返回 { styles, sections: [[block, ...], ...] }    │
│                                                          │
│  3. mammoth.extractRawText(buf)                          │
│     ↓ 提取纯文本（用于文本 diff 模式）                     │
│                                                          │
│  4. 按 section 对齐 → blockLevelDiff(s1, s2)            │
│     ↓ 段落级 htmldiff（仅对修改过的块 diff）              │
│                                                          │
│  5. measureAndPaginate(blocks, styles)                   │
│     ↓ 离屏 DOM 测量 → 元素边界分页 + 大表格行拆分         │
│                                                          │
│  6. 渲染: markupPageHtmls / previewPageHtmls / diffHtml │
│                                                          │
└─────────────────────────────────────────────────────────┘
```

### 2.3 用户交互流程

```
Documents.vue                         Compare.vue
┌──────────────┐                    ┌────────────────────┐
│ 勾选两个 Word │ → 点击"比较文档" → │ /compare?id1=&id2= │
│ 文档 checkbox │                    │ &name1=&name2=     │
└──────────────┘                    └────────────────────┘
                                      ↓
                                    下载 → 渲染 → Diff → 分页 → 显示
                                      ↓
                                    [修订标记] [原始样式] [左右对比] [逐行对比]
```

---

## 三、核心算法

### 3.1 分页算法（混合策略）

**问题**: docx-preview 的 `breakPages:true` 只按分节符分页（通常 3-4 个 section），不按内容高度自动分页。Word 的分页是分节符 + 内容溢出两种机制的组合。

**解决方案**: 混合分页

```
Step 1: docx-preview breakPages:true → 按分节符得到 N 个 section
Step 2: 对每个 section 提取块元素（flattenIntoBlocks）
Step 3: 对超长 section 用 measureAndPaginate 按高度子分页
         └── 离屏 DOM 测量每个块的实际高度
         └── 累积高度超过 PAGE_CONTENT_H 时换页
         └── 大表格（高度 > 页面高度）按行拆分
```

### 3.2 动态页面参数（从 docx 文件读取）

页面参数（宽度、高度、上下左右边距）从 docx-preview 渲染的 `<section class="docx">` 元素的内联样式中动态提取，不再硬编码。

```javascript
// docx-preview 渲染后，读取 section 的 inline style（pt 单位）
const firstDocx = container.querySelector('.docx')
// style 示例: "width: 595.3pt; min-height: 841.89pt; padding: 72pt 85.05pt 72pt 85.05pt;"
const ptToPx = (val) => Math.round(parseFloat(val) * 96 / 72)  // pt → px

// 响应式变量，自动更新页面布局和分页算法
const pageW = ref(793)       // ← 动态：ptToPx(style.width)
const pageH = ref(1123)      // ← 动态：ptToPx(style.minHeight)
const padTop = ref(96)       // ← 动态：ptToPx(style.paddingTop)
const padRight = ref(120)    // ← 动态：ptToPx(style.paddingRight)
const padBottom = ref(96)    // ← 动态：ptToPx(style.paddingBottom)
const padLeft = ref(120)     // ← 动态：ptToPx(style.paddingLeft)
const contentW = computed(() => pageW.value - padLeft.value - padRight.value)
const pageContentH = computed(() => pageH.value - padTop.value - padBottom.value)
```

页面容器样式通过 `:style="pageStyle"` 动态绑定，与文档真实边距完全一致。

### 3.3 段落级差异算法（blockLevelDiff）

**问题**: 全文 htmldiff 在大文档上极慢（docx-preview 输出 ~1M HTML，htmldiff 需 21 秒）。

**解决方案**: 段落级 diff

```
1. 将两个文档的 HTML 拆分为块数组 [block1, block2, ...]
2. 提取每个块的纯文本 → 用 diffArrays 比较文本数组
3. 未变化的块 → 直接使用 doc2 的 HTML（零开销）
4. 变化的块 → 配对后逐块 HtmlDiff.execute()（单块很小，毫秒级）
5. 纯新增/删除的块 → 包裹 .block-ins / .block-del 样式
```

**性能**: 全文 htmldiff 21s → 段落级 diff < 1s

### 3.4 块元素提取（flattenIntoBlocks）

docx-preview 输出结构：
```html
<section class="docx">
  <article>           ← 容器，需要展开
    <p>...</p>         ← 真实块
    <table>...</table> ← 真实块
    <article>          ← 嵌套容器
      <p>...</p>
    </article>
  </article>
</section>
```

算法递归展开 `ARTICLE`、`DIV`、`SECTION` 容器，提取叶子块（`P`、`TABLE`、`H1-H6` 等）。

### 3.5 表格宽度约束（normalizeTableColWidths）

**问题**: docx-preview 表格使用 `pt` 单位内联宽度（如 `<col style="width:97.55pt">`），绝对值之和可能超出内容区。直接用 CSS `width:100%` 无法约束，`table-layout:fixed` 无原始比例则均分列宽。

**解决方案**: 三层策略

**第一层 — JS 列宽归一化**（`normalizeTableColWidths()`）：
```
在 flattenIntoBlocks 提取表格块时，自动执行：
1. 读取 <col> 元素的 pt 宽度（或首行 <td>/<th> 宽度）
2. 计算各列占总宽度的百分比
3. 将 pt 绝对值替换为百分比

示例: 97.55pt + 129.65pt + 219pt = 446.2pt
  →   21.86%  +  29.06%  + 49.08% = 100%
```

**第二层 — CSS 约束**：
```css
.page-content table {
  max-width: 100% !important;
  width: 100% !important;
  table-layout: fixed !important;   /* 严格按声明宽度分配 */
  box-sizing: border-box;
}
.page-content td, .page-content th {
  word-wrap: break-word;             /* 长文本自动换行 */
  overflow-wrap: break-word;
}
```

**第三层 — 离屏测量一致**：测量容器注入同样的 CSS 约束，确保分页高度准确。

**效果**: 表格严格等于内容区宽度，列宽按原始 Word 比例分配，长文本自动换行，右边框正常显示。

### 3.6 大表格行拆分

当单个表格高度超过 `PAGE_CONTENT_H`（931px）时：

```
1. 提取 <thead>（表头，每个子表都重复）
2. 遍历 <tbody> 的 <tr>，累积行高度
3. 超过 PAGE_CONTENT_H 时，将已累积的行打包为子表格
4. 子表格格式: <table attrs><tbody><thead...><tr>...<tr>...</tbody></table>
```

---

## 四、文件结构

```
frontend/src/views/
├── Compare.vue           # 比较页面（核心，~420 行）
└── Documents.vue         # 文档列表（选择 checkbox + 比较按钮）

frontend/src/api/
└── document.js           # getDownloadUrl() 等 API

frontend/src/router/
└── index.js              # /compare 路由定义

frontend/tests/e2e/
├── compare.spec.js       # 比较功能单元测试（4 个 test）
├── compare-e2e.spec.js   # 完整 E2E 流程测试
└── fixtures/
    ├── test-upload.docx   # 测试文件 1
    └── test-upload2.docx  # 测试文件 2
```

---

## 五、关键代码说明

### 5.1 renderDocx(buffer)

用 docx-preview 渲染 DOCX，`breakPages: true` 尊重分节符，并动态提取页面参数：

```javascript
async function renderDocx(buffer) {
  await renderAsync(buffer, container, container, {
    breakPages: true,      // 按分节符分页
    ignoreWidth: false,    // 保留原始宽度
    ignoreHeight: false,   // 保留原始高度
  })

  // 从渲染结果提取真实页面参数（pt → px）
  const firstDocx = container.querySelector('.docx')
  // style 示例: "width:595.3pt; min-height:841.89pt; padding:72pt 85.05pt..."
  pageW.value = ptToPx(firstDocx.style.width)        // → 793px
  padTop.value = ptToPx(firstDocx.style.paddingTop)   // → 96px
  // ... 其余类推

  // flattenIntoBlocks 提取块时自动调用 normalizeTableColWidths
  // 返回 { styles, sections: [[block, ...], ...] }
}
```

### 5.2 measureAndPaginate(blocks, stylesHtml)

离屏 DOM 测量 + 分页：

```javascript
// 1. 创建隐藏容器（width = CONTENT_W）
// 2. 注入 docx-preview 样式 + 表格约束样式
// 3. 渲染所有块到容器中
// 4. requestAnimationFrame × 2（等待浏览器完成布局）
// 5. 遍历子元素 offsetHeight，累积分页
// 6. 超高表格按行拆分
// 7. 返回 { blocks, pages }
```

### 5.3 原始样式模式（loadPreview）

懒加载 — 仅在用户点击"原始样式"标签时执行：

```javascript
// breakPages:true → 每个 section 就是一个分节符分隔的页面
// 对超长 section → measureAndPaginate 子分页
// 结果: previewPageHtmlList（每页的 HTML 字符串数组）
```

---

## 六、部署流程

### 6.1 构建

```bash
cd frontend
pnpm build
```

### 6.2 部署到 192.168.100.170

```bash
# 同步构建产物
sshpass -p 'bidding' rsync -avz --delete dist/ \
  root@192.168.100.170:/tmp/frontend-dist/

# 复制到容器并重载 nginx
sshpass -p 'bidding' ssh root@192.168.100.170 \
  'docker cp /tmp/frontend-dist/. onlinedoc-frontend:/usr/share/nginx/html/ && \
   docker exec onlinedoc-frontend nginx -s reload'
```

### 6.3 E2E 测试

```bash
cd frontend
npx playwright test tests/e2e/compare-e2e.spec.js --timeout 180000
```

---

## 七、性能数据

| 指标 | 数值 | 说明 |
|------|------|------|
| 小文档比较（1.6KB × 2） | 4.4s | 含登录 + 导航 + 渲染 |
| 大文档比较（223KB + 179KB） | 14.8s | 含渲染 + diff + 分页 |
| 修订标记页数（v1.5 vs v1.6） | 56 页 | 与 Word 基本一致（±1 页） |
| 原始样式页数（v1.5） | 57 页 | 尊重分节符 + 内容分页 |
| htmldiff 性能 | < 1s | 段落级 diff（原全文 21s） |

---

## 八、已知限制

1. ~~**分页参数硬编码**~~（已解决 v1.1）: 页面参数现从 docx-preview 渲染结果动态读取
2. **无 lastRenderedPageBreak 支持**: 仅支持分节符（section break）和内容溢出分页，不支持 Word 的 `lastRenderedPageBreak`（渲染分页标记）
3. ~~**表格列宽**~~（已解决 v1.1）: pt 列宽自动归一化为百分比 + `table-layout:fixed` 严格约束
4. **图片/图表**: docx-preview 对复杂图表的渲染可能不完整
5. **页眉页脚**: 当前禁用了页眉页脚渲染（`renderHeaders: false`）
6. **diff 粒度**: 段落级 diff 无法检测段落内的细微格式变化（如字体、颜色）

---

## 九、演进方向

1. ~~**动态读取页面参数**~~（已实现 v1.1）
2. ~~**表格列宽从原始文件读取**~~（已实现 v1.1）
3. **显式分页符支持**: 检测 `<br style="page-break-before: always">` 等 CSS 分页标记
4. **diff 高亮优化**: 在原始样式模式中也叠加 diff 标记
5. **导出 PDF**: 将比较结果导出为 PDF 文件
6. **异步 Web Worker**: 将 htmldiff 和 mammoth 移到 Worker 中避免主线程阻塞

---

## 十、故障排查

### 问题：比较页面一直显示"正在计算差异..."
**原因**: JS 运行时错误（如非法 CSS 选择器），错误在 `requestAnimationFrame` 中不会传播到 Promise。  
**排查**: 打开浏览器控制台查看错误信息。

### 问题：表格溢出页面边缘
**原因**: docx-preview 使用 `pt` 单位内联宽度超出内容区。  
**解决**: 检查 `normalizeTableColWidths()` 是否正确将 `<col>`/`<td>` 的 pt 宽度转为百分比。若新增了没有 `<col>` 且首行无宽度的表格，`table-layout:fixed` 会均分列宽——此时需检查 docx-preview 的输出结构。

### 问题：分页与 Word 差异大
**原因**: 未尊重分节符，或 A4 参数不匹配。  
**排查**: 用 python-docx 检查原始文件的 `w:sectPr` 获取真实边距值。

```python
from docx import Document
from docx.oxml.ns import qn

doc = Document('file.docx')
for sp in doc.element.body.findall('.//' + qn('w:sectPr')):
    pgSz = sp.find(qn('w:pgSz'))
    pgMar = sp.find(qn('w:pgMar'))
    # w, h 单位为 twips (1/1440 inch)
    # 转 px: value / 1440 * 96
```

### 问题：原始样式模式只有几页
**原因**: `breakPages: true` 只按分节符分页，需要 `measureAndPaginate` 对超长 section 子分页。  
**检查**: `loadPreview()` 中是否对每个 section 调用了 `measureAndPaginate`。
