import { test, expect } from '@playwright/test'
import path from 'path'
import { fileURLToPath } from 'url'

const __dirname = path.dirname(fileURLToPath(import.meta.url))

const TEST_USER = { username: 'admin', password: 'admin123' }
const TEST_FILE1 = path.resolve(__dirname, '../fixtures/test-upload.docx')
const TEST_FILE2 = path.resolve(__dirname, '../fixtures/test-upload2.docx')
const FILE1_NAME = 'test-upload.docx'
const FILE2_NAME = 'test-upload2.docx'

async function login(page) {
  await page.goto('/login')
  const loginPanel = page.locator('.el-tab-pane').first()
  await loginPanel.getByPlaceholder('用户名').fill(TEST_USER.username)
  await loginPanel.getByPlaceholder('密码').fill(TEST_USER.password)
  await loginPanel.getByRole('button', { name: '登录' }).click()
  await expect(page).toHaveURL(/\/documents/, { timeout: 10000 })
}

async function ensureFileUploaded(page, filePath, fileName) {
  const row = page.locator('.el-table__row', { hasText: fileName })
  if (await row.count() === 0) {
    const fileInput = page.locator('input[type="file"]')
    await fileInput.setInputFiles(filePath)
    await expect(page.getByText('上传成功')).toBeVisible({ timeout: 15000 })
    await page.waitForTimeout(1000)
  }
}

test('完整比较流程：选择两个文件 → 点击比较 → 进入比较页', async ({ page }) => {
  await login(page)

  // 1. 确保两个文件存在
  await ensureFileUploaded(page, TEST_FILE1, FILE1_NAME)
  await ensureFileUploaded(page, TEST_FILE2, FILE2_NAME)
  await page.screenshot({ path: 'tests/e2e/screenshots/01-documents-list.png' })

  // 2. 选择第一个文件
  const row1 = page.locator('.el-table__row', { hasText: FILE1_NAME }).first()
  await row1.locator('.el-checkbox').click()
  await page.screenshot({ path: 'tests/e2e/screenshots/02-selected-one.png' })

  // 3. 选择第二个文件
  const row2 = page.locator('.el-table__row', { hasText: FILE2_NAME }).first()
  await row2.locator('.el-checkbox').click()

  const compareBtn = page.getByRole('button', { name: /比较文档/ })
  await expect(compareBtn).toBeEnabled()
  await page.screenshot({ path: 'tests/e2e/screenshots/03-selected-two.png' })

  // 4. 点击比较按钮
  await compareBtn.click()
  await expect(page).toHaveURL(/\/compare\?/, { timeout: 10000 })

  // 5. 等待比较页面加载
  console.log('[E2E] Compare page URL:', page.url())
  await page.screenshot({ path: 'tests/e2e/screenshots/04-compare-loading.png' })

  // 等待 loading 消失
  const loadingEl = page.locator('.compare-loading')
  if (await loadingEl.isVisible()) {
    await expect(loadingEl).toBeHidden({ timeout: 30000 })
  }

  await page.screenshot({ path: 'tests/e2e/screenshots/05-compare-loaded.png' })

  // 6. 检查是否有错误
  const errorEl = page.locator('.compare-error')
  if (await errorEl.isVisible()) {
    const errorText = await errorEl.textContent()
    console.log('[E2E] Compare error:', errorText)
    await page.screenshot({ path: 'tests/e2e/screenshots/06-compare-error.png' })
    throw new Error('Compare page shows error: ' + errorText)
  }

  // 7. 验证修订标记视图渲染（默认模式）
  const markupContent = page.locator('.markup-page')
  await expect(markupContent).toBeVisible({ timeout: 15000 })
  console.log('[E2E] Markup view rendered')

  await page.screenshot({ path: 'tests/e2e/screenshots/07-markup-view.png' })

  // 8. 验证统计标签显示
  const addedTag = page.locator('.compare-stats .el-tag--success')
  await expect(addedTag).toBeVisible()
  const removedTag = page.locator('.compare-stats .el-tag--danger')
  await expect(removedTag).toBeVisible()
  console.log('[E2E] Diff stats visible')

  // 9. 切换到左右对比模式
  await page.getByText('左右对比').click()
  await page.waitForTimeout(500)
  const diffWrapper = page.locator('.d2h-wrapper')
  await expect(diffWrapper).toBeVisible({ timeout: 10000 })
  await page.screenshot({ path: 'tests/e2e/screenshots/08-side-mode.png' })

  // 10. 切换到逐行对比模式
  await page.getByText('逐行对比').click()
  await page.waitForTimeout(500)
  await page.screenshot({ path: 'tests/e2e/screenshots/09-inline-mode.png' })

  // 11. 切回修订标记模式
  await page.getByText('修订标记').click()
  await page.waitForTimeout(500)
  await expect(markupContent).toBeVisible()
  await page.screenshot({ path: 'tests/e2e/screenshots/10-markup-again.png' })

  console.log('[E2E] Test completed successfully')
})
