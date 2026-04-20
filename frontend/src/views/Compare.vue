<template>
  <div class="compare-container">
    <div class="compare-header">
      <el-button @click="goBack" :icon="ArrowLeft">返回</el-button>
      <span class="compare-title">
        文档比较：{{ name1 }} <em>vs</em> {{ name2 }}
      </span>
      <div class="compare-stats" v-if="diffStats">
        <el-tag type="success" size="small">+{{ diffStats.added }} 新增</el-tag>
        <el-tag type="danger" size="small">-{{ diffStats.removed }} 删除</el-tag>
        <el-tag type="info" size="small">{{ diffStats.unchanged }} 未变</el-tag>
      </div>
      <div class="compare-mode">
        <el-radio-group v-model="viewMode" size="small">
          <el-radio-button value="markup">修订标记</el-radio-button>
          <el-radio-button value="preview">原始样式</el-radio-button>
          <el-radio-button value="side">左右对比</el-radio-button>
          <el-radio-button value="inline">逐行对比</el-radio-button>
        </el-radio-group>
      </div>
    </div>

    <div v-if="loading" class="compare-loading">
      <el-icon class="is-loading" :size="48"><Loading /></el-icon>
      <p>{{ loadingText }}</p>
    </div>

    <div v-else-if="error" class="compare-error">
      <el-result icon="error" :title="error">
        <template #extra>
          <el-button type="primary" @click="goBack">返回文档列表</el-button>
        </template>
      </el-result>
    </div>

    <!-- 修订标记模式：docx-preview 渲染 + 段落级 htmldiff -->
    <div v-else-if="viewMode === 'markup'" class="compare-body page-view">
      <div v-html="docxStyles" class="docx-style-inject"></div>
      <div v-for="(html, pi) in markupPageHtmls" :key="'mk'+pi" class="markup-page" :style="pageStyle">
        <section class="docx page-content" v-html="html"></section>
        <span class="page-number">{{ pi + 1 }} / {{ markupPageHtmls.length }}</span>
      </div>
    </div>

    <!-- 原始样式模式：docx-preview（仅 doc1，无 diff） -->
    <div v-else-if="viewMode === 'preview'" class="compare-body page-view">
      <div v-html="docxStyles" class="docx-style-inject"></div>
      <div v-for="(html, pi) in previewPageHtmls" :key="'pv'+pi" class="markup-page" :style="pageStyle">
        <section class="docx page-content" v-html="html"></section>
        <span class="page-number">{{ pi + 1 }} / {{ previewPageHtmls.length }}</span>
      </div>
    </div>

    <!-- 左右对比 / 逐行对比模式 -->
    <div v-else class="compare-body diff-view" v-html="diffHtml"></div>
  </div>
</template>

<script setup>
import { ref, computed, watch, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowLeft, Loading } from '@element-plus/icons-vue'
import { renderAsync } from 'docx-preview'
import * as mammoth from 'mammoth'
import HtmlDiff from 'htmldiff-js'
import { diffWordsWithSpace, createPatch, diffArrays } from 'diff'
import { html as diff2html } from 'diff2html'
import 'diff2html/bundles/css/diff2html.min.css'

const route = useRoute()
const router = useRouter()

const loading = ref(true)
const loadingText = ref('正在加载文档...')
const error = ref(null)
const viewMode = ref('markup')

const docxStyles = ref('')

// 修订标记模式
const markupBlocks = ref([])
const markupPages = ref([])

// 原始样式模式（breakPages:true，每个 section 就是一页）
const previewPageHtmlList = ref([])
const previewLoaded = ref(false)
let docBuffer1 = null

// 文本 diff
const diffParts = ref([])
const unifiedDiff = ref('')

// A4 分页参数 — 默认值，会在 renderDocx 中从文档实际 sectPr 动态更新
const pageW = ref(793)
const pageH = ref(1123)
const padTop = ref(96)
const padBottom = ref(96)
const padLeft = ref(120)
const padRight = ref(120)
const contentW = computed(() => pageW.value - padLeft.value - padRight.value)
const pageContentH = computed(() => pageH.value - padTop.value - padBottom.value)

/** 动态页面样式（绑定到 .markup-page） */
const pageStyle = computed(() => ({
  width: pageW.value + 'px',
  minHeight: pageH.value + 'px',
  padding: `${padTop.value}px ${padRight.value}px ${padBottom.value}px ${padLeft.value}px`,
}))

const id1 = route.query.id1
const id2 = route.query.id2
const name1 = route.query.name1 || '文档1'
const name2 = route.query.name2 || '文档2'

const diffStats = computed(() => {
  if (!diffParts.value.length) return null
  let added = 0, removed = 0, unchanged = 0
  for (const part of diffParts.value) {
    const count = part.value.split('\n').filter(l => l.trim()).length || 1
    if (part.added) added += count
    else if (part.removed) removed += count
    else unchanged += count
  }
  return { added, removed, unchanged }
})

const markupPageHtmls = computed(() =>
  markupPages.value.map(page => page.map(i => markupBlocks.value[i]).join(''))
)

const previewPageHtmls = computed(() => previewPageHtmlList.value)

const diffHtml = computed(() => {
  if (!unifiedDiff.value) return ''
  return diff2html(unifiedDiff.value, {
    outputFormat: viewMode.value === 'side' ? 'side-by-side' : 'line-by-line',
    drawFileList: false,
    matching: 'words',
    renderNothingWhenEmpty: false
  })
})

// 切到原始样式时，懒加载 breakPages:true 渲染
watch(viewMode, async (mode) => {
  if (mode === 'preview' && !previewLoaded.value && docBuffer1) {
    await loadPreview()
  }
})

onMounted(() => runCompare())

/* ========== 核心逻辑 ========== */

async function fetchDocBuffer(id) {
  const token = localStorage.getItem('token')
  const res = await fetch(`/api/documents/${id}/download`, {
    headers: { Authorization: `Bearer ${token}` }
  })
  if (!res.ok) throw new Error(`下载文档失败 (${res.status})`)
  return res.arrayBuffer()
}

/**
 * 用 docx-preview 渲染，返回 { styles, sections }
 * sections: 按分节符分隔的块数组的数组 [[block, block], [block, block], ...]
 */
async function renderDocx(buffer) {
  const container = document.createElement('div')
  await renderAsync(buffer, container, container, {
    breakPages: true,
    inWrapper: true,
    className: 'docx',
    ignoreWidth: false,
    ignoreHeight: false,
    renderHeaders: false,
    renderFooters: false,
    renderFootnotes: true,
    renderEndnotes: true,
  })

  // 从 docx-preview 渲染的 section 提取真实页面参数（pt → px）
  const firstDocx = container.querySelector('.docx')
  if (firstDocx) {
    const ptToPx = (val) => {
      const m = val?.match(/([\d.]+)\s*pt/)
      return m ? Math.round(parseFloat(m[1]) * 96 / 72) : 0
    }
    const s = firstDocx.style
    const w = ptToPx(s.width)
    const mh = ptToPx(s.minHeight)
    const pt_ = ptToPx(s.paddingTop)
    const pr_ = ptToPx(s.paddingRight)
    const pb_ = ptToPx(s.paddingBottom)
    const pl_ = ptToPx(s.paddingLeft)
    if (w) pageW.value = w
    if (mh) pageH.value = mh
    if (pt_) padTop.value = pt_
    if (pr_) padRight.value = pr_
    if (pb_) padBottom.value = pb_
    if (pl_) padLeft.value = pl_
  }

  const styleEls = container.querySelectorAll('style')
  const styles = Array.from(styleEls).map(s => s.outerHTML).join('\n')
  styleEls.forEach(s => s.remove())

  const docxEls = container.querySelectorAll('.docx')
  const sections = []
  for (const el of docxEls) {
    const blocks = []
    flattenIntoBlocks(el, blocks)
    sections.push(blocks)
  }

  return { styles, sections }
}

/** HTML → 扁平化的块元素 outerHTML 数组（展开 article/div/section 容器） */
function parseBlocks(html) {
  const div = document.createElement('div')
  div.innerHTML = html
  const blocks = []
  flattenIntoBlocks(div, blocks)
  return blocks.length > 0 ? blocks : (html.trim() ? [html] : [])
}

const WRAPPER_TAGS = new Set(['ARTICLE', 'DIV', 'SECTION'])

/** 递归展开容器元素，提取叶子块（p、table、h1-h6 等） */
function flattenIntoBlocks(parent, blocks) {
  for (const child of parent.children) {
    if (WRAPPER_TAGS.has(child.tagName) && child.children.length > 1) {
      flattenIntoBlocks(child, blocks)
    } else {
      // 表格块需要归一化列宽（pt → 百分比）
      if (child.tagName === 'TABLE') {
        normalizeTableColWidths(child)
      }
      blocks.push(child.outerHTML)
    }
  }
}

/**
 * 将表格内 pt 绝对列宽转为百分比，保留原始比例。
 * docx-preview 输出 <col style="width:97.55pt"> 或 <td style="width:97.55pt">，
 * 这些绝对值可能超出内容区。转百分比后配合 table-layout:fixed 即可严格约束。
 */
function normalizeTableColWidths(table) {
  // 优先处理 <col> 元素
  const cols = table.querySelectorAll('col')
  if (cols.length > 0) {
    let total = 0
    const widths = []
    for (const col of cols) {
      const w = parseFloat(col.style.width) || 0
      widths.push(w)
      total += w
    }
    if (total > 0) {
      cols.forEach((col, i) => {
        col.style.width = (widths[i] / total * 100).toFixed(2) + '%'
      })
      return // col 已设置，fixed 模式不需要再处理 td
    }
  }

  // 没有 <col> 时，处理首行单元格宽度
  const firstRow = table.querySelector('tr')
  if (!firstRow) return
  const cells = firstRow.querySelectorAll(':scope > td, :scope > th')
  let total = 0
  const widths = []
  for (const cell of cells) {
    const w = parseFloat(cell.style.width) || 0
    widths.push(w)
    total += w
  }
  if (total > 0) {
    cells.forEach((cell, i) => {
      cell.style.width = (widths[i] / total * 100).toFixed(2) + '%'
    })
  }
}

/** 从 HTML 提取纯文本（用于 diffArrays 比较） */
function blockText(html) {
  const div = document.createElement('div')
  div.innerHTML = html
  return div.textContent.trim().replace(/\s+/g, ' ')
}

/**
 * 段落级 diff：对两组块做 diffArrays，
 * 仅对修改过的块调用 HtmlDiff（单个块很小，毫秒级）
 */
function blockLevelDiff(blocks1, blocks2) {
  const texts1 = blocks1.map(blockText)
  const texts2 = blocks2.map(blockText)
  const changes = diffArrays(texts1, texts2)

  const result = []
  let i1 = 0, i2 = 0, ci = 0

  while (ci < changes.length) {
    const c = changes[ci]

    if (!c.added && !c.removed) {
      for (let j = 0; j < c.count; j++) {
        result.push(blocks2[i2++])
        i1++
      }
      ci++
    } else if (c.removed && ci + 1 < changes.length && changes[ci + 1].added) {
      // 删除 + 新增 配对 → 逐块 inline diff
      const del = c, add = changes[ci + 1]
      const pairs = Math.min(del.count, add.count)
      for (let j = 0; j < pairs; j++) {
        result.push(HtmlDiff.execute(blocks1[i1++], blocks2[i2++]))
      }
      for (let j = pairs; j < del.count; j++) {
        result.push(`<div class="block-del">${blocks1[i1++]}</div>`)
      }
      for (let j = pairs; j < add.count; j++) {
        result.push(`<div class="block-ins">${blocks2[i2++]}</div>`)
      }
      ci += 2
    } else if (c.removed) {
      for (let j = 0; j < c.count; j++) {
        result.push(`<div class="block-del">${blocks1[i1++]}</div>`)
      }
      ci++
    } else {
      for (let j = 0; j < c.count; j++) {
        result.push(`<div class="block-ins">${blocks2[i2++]}</div>`)
      }
      ci++
    }
  }
  return result
}

/**
 * 测量块高度 → 按元素边界分页
 * 超高的表格会按行拆分成多个子块
 */
function measureAndPaginate(inputBlocks, stylesHtml) {
  return new Promise((resolve, reject) => {
    const container = document.createElement('div')
    const cw = contentW.value
    const pch = pageContentH.value
    container.style.cssText =
      `position:absolute;left:-9999px;top:0;visibility:hidden;width:${cw}px;`

    if (stylesHtml) {
      const sd = document.createElement('div')
      sd.innerHTML = stylesHtml
      container.appendChild(sd)
    }

    // 约束表格宽度，与页面渲染一致
    const constrainStyle = document.createElement('style')
    constrainStyle.textContent = `.docx table{max-width:100%!important;width:100%!important;table-layout:fixed!important;box-sizing:border-box}.docx td,.docx th{word-wrap:break-word;overflow-wrap:break-word}`
    container.appendChild(constrainStyle)

    const section = document.createElement('section')
    section.className = 'docx'
    section.style.cssText =
      'overflow:visible!important;height:auto!important;display:block!important;' +
      'position:static!important;padding:0!important;box-shadow:none!important;background:none!important;'
    section.innerHTML = inputBlocks.join('')
    container.appendChild(section)
    document.body.appendChild(container)

    requestAnimationFrame(() => {
      requestAnimationFrame(() => {
        try {
          // 第一遍：拆分超高元素（如大表格按行拆分）
          const finalBlocks = []
          const children = Array.from(section.children)
          for (const child of children) {
            const h = child.offsetHeight
            if (h > pch && child.tagName === 'TABLE') {
              const thead = child.querySelector('thead')
              const theadHtml = thead ? thead.outerHTML : ''
              const tbody = child.querySelector('tbody')
              const rows = tbody
                ? tbody.querySelectorAll(':scope > tr')
                : child.querySelectorAll(':scope > tr')
              const tableOpen = child.outerHTML.match(/^<table[^>]*>/)?.[0] || '<table>'
              const rowArr = Array.from(rows)
              let group = theadHtml
              let groupH = thead ? thead.offsetHeight : 0
              for (const row of rowArr) {
                const rh = row.offsetHeight
                if (groupH + rh > pch && group !== theadHtml) {
                  finalBlocks.push(tableOpen + '<tbody>' + group + '</tbody></table>')
                  group = theadHtml
                  groupH = thead ? thead.offsetHeight : 0
                }
                group += row.outerHTML
                groupH += rh
              }
              if (group !== theadHtml || rowArr.length === 0) {
                finalBlocks.push(tableOpen + '<tbody>' + group + '</tbody></table>')
              }
            } else {
              finalBlocks.push(child.outerHTML)
            }
          }

          // 第二遍：重新测量并分页
          section.innerHTML = finalBlocks.join('')
          void section.offsetHeight

          const measured = section.children
          const pages = []
          let page = []
          let accH = 0

          for (let i = 0; i < measured.length; i++) {
            const h = measured[i].offsetHeight
            if (accH + h > pch && page.length > 0) {
              pages.push(page)
              page = [i]
              accH = h
            } else {
              page.push(i)
              accH += h
            }
          }
          if (page.length > 0) pages.push(page)

          document.body.removeChild(container)
          const resultPages = pages.length > 0 ? pages : [[...Array(finalBlocks.length).keys()]]
          resolve({ blocks: finalBlocks, pages: resultPages })
        } catch (e) {
          document.body.removeChild(container)
          reject(e)
        }
      })
    })
  })
}

/**
 * 用 breakPages:true 渲染原始文档，按 section 分页后对超长 section 再按高度分页
 */
async function loadPreview() {
  const container = document.createElement('div')
  await renderAsync(docBuffer1, container, container, {
    breakPages: true,
    inWrapper: true,
    className: 'docx',
    ignoreWidth: false,
    ignoreHeight: false,
    renderHeaders: false,
    renderFooters: false,
    renderFootnotes: true,
    renderEndnotes: true,
  })

  const styleEls = container.querySelectorAll('style')
  const styles = Array.from(styleEls).map(s => s.outerHTML).join('\n')
  docxStyles.value = styles

  // 每个 section 对应一个分节符分隔的页面
  const sections = container.querySelectorAll('.docx')
  const allPages = []

  for (const section of sections) {
    const sectionBlocks = []
    flattenIntoBlocks(section, sectionBlocks)

    if (sectionBlocks.length === 0) {
      allPages.push(section.innerHTML || '')
      continue
    }

    // 对超长 section 进行子分页
    const result = await measureAndPaginate(sectionBlocks, styles)
    for (const page of result.pages) {
      allPages.push(page.map(i => result.blocks[i]).join(''))
    }
  }

  previewPageHtmlList.value = allPages
  previewLoaded.value = true
}

async function runCompare() {
  if (!id1 || !id2) {
    error.value = '缺少文档参数'
    loading.value = false
    return
  }

  try {
    loadingText.value = '正在下载文档...'
    const [buf1, buf2] = await Promise.all([fetchDocBuffer(id1), fetchDocBuffer(id2)])
    docBuffer1 = buf1  // 缓存用于原始样式模式懒加载

    loadingText.value = '正在渲染文档...'
    const [doc1, doc2, text1, text2] = await Promise.all([
      renderDocx(buf1),
      renderDocx(buf2),
      mammoth.extractRawText({ arrayBuffer: buf1 }).then(r => r.value || ''),
      mammoth.extractRawText({ arrayBuffer: buf2 }).then(r => r.value || ''),
    ])

    docxStyles.value = doc1.styles + '\n' + doc2.styles

    loadingText.value = '正在计算差异...'
    // 按 section（分节符）对齐 diff，再对每个 section 子分页
    const allBlocks = []
    const allPages = []
    const maxSections = Math.max(doc1.sections.length, doc2.sections.length)
    for (let si = 0; si < maxSections; si++) {
      const s1 = doc1.sections[si] || []
      const s2 = doc2.sections[si] || []
      const diffBlocks = s1.length > 0 && s2.length > 0
        ? blockLevelDiff(s1, s2)
        : s2.length > 0 ? s2 : s1.map(b => `<div class="block-del">${b}</div>`)
      const result = await measureAndPaginate(diffBlocks, docxStyles.value)
      const offset = allBlocks.length
      allBlocks.push(...result.blocks)
      for (const page of result.pages) {
        allPages.push(page.map(i => i + offset))
      }
    }
    markupBlocks.value = allBlocks
    markupPages.value = allPages

    diffParts.value = diffWordsWithSpace(text1, text2)
    unifiedDiff.value = createPatch(name1, text1, text2, name1, name2, { context: 5 })

    loading.value = false
  } catch (err) {
    console.error('Compare failed:', err)
    error.value = '比较失败: ' + (err.message || '未知错误')
    loading.value = false
  }
}

function goBack() {
  router.push('/documents')
}
</script>

<style scoped lang="scss">
.compare-container {
  display: flex;
  flex-direction: column;
  height: 100vh;
  background: #f5f5f5;
  overflow: hidden;
}

.compare-header {
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 12px 24px;
  background: #fff;
  border-bottom: 1px solid #e8e8e8;
  flex-shrink: 0;

  .compare-title {
    font-size: 16px;
    font-weight: 500;
    flex: 1;

    em {
      font-style: normal;
      color: #909399;
      margin: 0 6px;
    }
  }

  .compare-stats {
    display: flex;
    gap: 8px;
  }
}

.compare-loading,
.compare-error {
  flex: 1;
  display: flex;
  flex-direction: column;
  justify-content: center;
  align-items: center;
  gap: 16px;

  .is-loading {
    animation: rotate 1.5s linear infinite;
  }
}

.compare-body {
  flex: 1;
  overflow: auto;
  padding: 0;
}

// ========== A4 分页视图 ==========
.page-view {
  background: #e0e0e0;
  padding: 24px 0 48px;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 24px;
  position: relative;
}

.docx-style-inject {
  position: absolute;
  width: 0;
  height: 0;
  overflow: hidden;
  pointer-events: none;
}

.markup-page {
  // width / min-height / padding 由 :style="pageStyle" 动态设置（从 docx 实际页边距读取）
  background: #fff;
  box-shadow:
    0 1px 4px rgba(0, 0, 0, 0.12),
    0 4px 16px rgba(0, 0, 0, 0.08);
  border-radius: 2px;
  box-sizing: border-box;
  position: relative;
  flex-shrink: 0;
}

.page-content {
  width: 100% !important;
  max-width: 100% !important;
  overflow: visible !important;
  height: auto !important;
  display: block !important;
  position: static !important;
  padding: 0 !important;
  box-shadow: none !important;
  background: none !important;

  // 列宽已在 normalizeTableColWidths() 中转为百分比，配合 fixed 严格约束
  :deep(table) {
    max-width: 100% !important;
    width: 100% !important;
    table-layout: fixed !important;
    box-sizing: border-box;
  }

  :deep(td),
  :deep(th) {
    word-wrap: break-word;
    overflow-wrap: break-word;
  }
}

.page-number {
  position: absolute;
  bottom: 28px;
  left: 0;
  right: 0;
  text-align: center;
  font-size: 11px;
  color: #bbb;
  pointer-events: none;
}

// ========== docx-preview 内容覆盖 ==========
.page-content :deep(table) {
  border-collapse: collapse;
}

// ========== Diff 标记样式 ==========
.page-content {
  :deep(ins) {
    background: rgba(0, 176, 80, 0.15);
    color: #006100;
    text-decoration: none;
    border-bottom: 2px solid #00b050;
    padding: 0 1px;
  }

  :deep(del) {
    background: rgba(255, 0, 0, 0.1);
    color: #c00000;
    text-decoration: line-through;
    text-decoration-color: #c00000;
    padding: 0 1px;
  }
}

// 块级 diff 标记
:deep(.block-del) {
  background: rgba(255, 0, 0, 0.05);
  border-left: 3px solid #c00000;
  padding-left: 8px;

  * {
    color: #c00000 !important;
    text-decoration: line-through;
  }
}

:deep(.block-ins) {
  background: rgba(0, 176, 80, 0.05);
  border-left: 3px solid #00b050;
  padding-left: 8px;

  * {
    color: #006100 !important;
  }
}

// ========== 响应式 ==========
@media (max-width: 860px) {
  .markup-page {
    width: calc(100% - 32px) !important;
    min-height: 600px !important;
    padding: 48px 40px !important;
  }
}

// ========== 左右对比 / 逐行对比 ==========
.diff-view {
  :deep(.d2h-wrapper) { min-height: 100%; }
  :deep(.d2h-file-header) { display: none; }

  :deep(.d2h-code-side-linenumber) {
    min-width: 56px; width: 56px; max-width: 56px;
    padding: 0 10px 0 4px; text-align: right; overflow: visible;
    white-space: nowrap; box-sizing: border-box; flex-shrink: 0;
    font-size: 12px; color: #999; border-right: 1px solid #e8e8e8; user-select: none;
  }

  :deep(.d2h-code-linenumber) {
    min-width: 80px; width: 80px; max-width: 80px;
    padding: 0 10px 0 4px; text-align: right; overflow: visible;
    white-space: nowrap; box-sizing: border-box; flex-shrink: 0;
    font-size: 12px; color: #999; border-right: 1px solid #e8e8e8; user-select: none;
  }

  :deep(.d2h-code-line-ctn) {
    font-size: 13px; font-family: 'Courier New', Courier, monospace;
    white-space: pre-wrap; word-break: break-word; padding-left: 12px;
  }

  :deep(.d2h-code-side-line) { padding: 0; }
  :deep(.d2h-code-line-prefix) { flex-shrink: 0; width: 16px; display: inline-block; user-select: none; }
  :deep(ins) { background: #acf2bd; text-decoration: none; }
  :deep(del) { background: #fdb8c0; text-decoration: none; }
  :deep(.d2h-diff-table) { table-layout: fixed; width: 100%; }
  :deep(td.d2h-code-side-linenumber) { width: 56px; min-width: 56px; max-width: 56px; }
  :deep(td.d2h-code-side-line) { overflow: hidden; }
  :deep(.d2h-info) { font-size: 12px; color: #8e8e8e; padding: 4px 12px; }
}

@keyframes rotate {
  from { transform: rotate(0deg); }
  to { transform: rotate(360deg); }
}
</style>
