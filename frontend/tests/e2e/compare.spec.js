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

async function cleanupFile(page, fileName) {
  const row = page.locator('.el-table__row', { hasText: fileName })
  if (await row.count() > 0) {
    await row.first().getByText('删除').click()
    await page.getByRole('button', { name: '确定' }).click()
    await expect(page.getByText('删除成功')).toBeVisible({ timeout: 5000 })
    await page.waitForTimeout(1000)
  }
}

test.describe('文档比较功能', () => {

  test.beforeEach(async ({ page }) => {
    await login(page)
  })

  test('1. 上传两个文档并选择比较', async ({ page }) => {
    // 确保两个测试文件存在
    await ensureFileUploaded(page, TEST_FILE1, FILE1_NAME)
    await ensureFileUploaded(page, TEST_FILE2, FILE2_NAME)

    // 验证比较按钮初始禁用
    const compareBtn = page.getByRole('button', { name: /比较文档/ })
    await expect(compareBtn).toBeDisabled()

    // 选择第一个文档（点击行的 checkbox）
    const row1 = page.locator('.el-table__row', { hasText: FILE1_NAME }).first()
    await row1.locator('.el-checkbox').click()

    // 比较按钮仍然禁用（只选了1个）
    await expect(compareBtn).toBeDisabled()

    // 按钮显示第一个文件名
    await expect(compareBtn).toContainText(FILE1_NAME)

    // 选择第二个文档
    const row2 = page.locator('.el-table__row', { hasText: FILE2_NAME }).first()
    await row2.locator('.el-checkbox').click()

    // 比较按钮变为可用
    await expect(compareBtn).toBeEnabled()

    // 按钮显示两个文件名
    await expect(compareBtn).toContainText(FILE1_NAME)
    await expect(compareBtn).toContainText(FILE2_NAME)
  })

  test('2. 点击比较跳转到比较页面', async ({ page }) => {
    await ensureFileUploaded(page, TEST_FILE1, FILE1_NAME)
    await ensureFileUploaded(page, TEST_FILE2, FILE2_NAME)

    // 选择两个文档
    const row1 = page.locator('.el-table__row', { hasText: FILE1_NAME }).first()
    await row1.locator('.el-checkbox').click()
    const row2 = page.locator('.el-table__row', { hasText: FILE2_NAME }).first()
    await row2.locator('.el-checkbox').click()

    // 点击比较按钮
    const compareBtn = page.getByRole('button', { name: /比较文档/ })
    await expect(compareBtn).toBeEnabled()
    await compareBtn.click()

    // 验证跳转到比较页面
    await expect(page).toHaveURL(/\/compare\?/, { timeout: 10000 })

    // 验证 URL 包含两个文档 ID
    const url = page.url()
    expect(url).toContain('id1=')
    expect(url).toContain('id2=')

    // 验证页面标题显示两个文件名
    await expect(page.locator('.compare-title')).toContainText(FILE1_NAME, { timeout: 5000 })
    await expect(page.locator('.compare-title')).toContainText(FILE2_NAME)

    // 验证返回按钮存在
    await expect(page.getByRole('button', { name: '返回', exact: true })).toBeVisible()
  })

  test('3. 比较页面加载编辑器', async ({ page }) => {
    await ensureFileUploaded(page, TEST_FILE1, FILE1_NAME)
    await ensureFileUploaded(page, TEST_FILE2, FILE2_NAME)

    // 选择并点击比较
    const row1 = page.locator('.el-table__row', { hasText: FILE1_NAME }).first()
    await row1.locator('.el-checkbox').click()
    const row2 = page.locator('.el-table__row', { hasText: FILE2_NAME }).first()
    await row2.locator('.el-checkbox').click()
    await page.getByRole('button', { name: /比较文档/ }).click()
    await expect(page).toHaveURL(/\/compare\?/, { timeout: 10000 })

    // 等待 loading 消失
    const loadingEl = page.locator('.compare-loading')
    await expect(loadingEl).toBeHidden({ timeout: 30000 })

    // 验证修订标记视图渲染（默认模式）
    const markupContent = page.locator('.markup-page')
    await expect(markupContent).toBeVisible({ timeout: 15000 })
  })

  test('4. 比较页面返回按钮', async ({ page }) => {
    await ensureFileUploaded(page, TEST_FILE1, FILE1_NAME)
    await ensureFileUploaded(page, TEST_FILE2, FILE2_NAME)

    // 导航到比较页面
    const row1 = page.locator('.el-table__row', { hasText: FILE1_NAME }).first()
    await row1.locator('.el-checkbox').click()
    const row2 = page.locator('.el-table__row', { hasText: FILE2_NAME }).first()
    await row2.locator('.el-checkbox').click()
    await page.getByRole('button', { name: /比较文档/ }).click()
    await expect(page).toHaveURL(/\/compare\?/, { timeout: 10000 })

    // 点击返回
    await page.getByRole('button', { name: '返回' }).click()
    await expect(page).toHaveURL(/\/documents/, { timeout: 10000 })
  })

  test.afterAll(async ({ browser }) => {
    // 清理测试文件
    const context = await browser.newContext()
    const page = await context.newPage()
    await login(page)
    await cleanupFile(page, FILE1_NAME)
    await cleanupFile(page, FILE2_NAME)
    await context.close()
  })
})
