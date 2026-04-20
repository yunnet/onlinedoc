const { chromium } = require('@playwright/test');

(async () => {
  const browser = await chromium.launch({
    executablePath: '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome',
    headless: true,
    args: ['--no-sandbox', '--disable-setuid-sandbox']
  });

  const context = await browser.newContext();
  const page = await context.newPage();

  page.on('console', msg => {
    console.log(`[${msg.type()}] ${msg.text()}`);
  });

  // Login first
  console.log('Logging in...');
  await page.goto('http://localhost:5173/#/login', {
    waitUntil: 'networkidle',
    timeout: 30000
  });

  await page.fill('input[placeholder="用户名"]', 'admin');
  await page.fill('input[placeholder="密码"]', 'admin123');
  await page.click('.login-button');
  await page.waitForTimeout(3000);

  // Select 2 documents and navigate to compare
  console.log('Selecting documents...');
  const firstRow = page.locator('.el-table__body tr').first();
  await firstRow.locator('.el-checkbox__input').click();
  await page.waitForTimeout(300);

  const secondRow = page.locator('.el-table__body tr').nth(1);
  await secondRow.locator('.el-checkbox__input').click();
  await page.waitForTimeout(300);

  await page.click('button:has-text("比较文档")');
  console.log('Waiting for OnlyOffice to load...');
  await page.waitForTimeout(15000);

  console.log('\n=== Debugging OnlyOffice Toolbar ===\n');

  // Check page structure
  const pageStructure = await page.evaluate(() => {
    const compareContainer = document.querySelector('.compare-container');
    const compareBody = document.querySelector('.compare-body');
    const compareContent = document.querySelector('.compare-content');
    const onlyofficeCompare = document.querySelector('#onlyoffice-compare');
    const loading = document.querySelector('.compare-loading');
    const error = document.querySelector('.compare-error');

    // Get the inner HTML of compare-container
    const containerHTML = compareContainer?.innerHTML?.substring(0, 2000);

    return {
      hasCompareContainer: !!compareContainer,
      hasCompareBody: !!compareBody,
      hasCompareContent: !!compareContent,
      hasOnlyofficeCompare: !!onlyofficeCompare,
      hasLoading: !!loading,
      hasError: !!error,
      containerHTML
    };
  });

  console.log('Page structure:', JSON.stringify(pageStructure, null, 2));

  // Get all toolbar elements
  const toolbarInfo = await page.evaluate(() => {
    // Find all tabs in the header
    const tabs = document.querySelectorAll('.exstrap-wrap span, .tab, [role="tab"]');
    const tabTexts = Array.from(tabs).map(t => t.textContent.trim());

    // Find all buttons in toolbar
    const buttons = document.querySelectorAll('button, .btn, .toolbar-btn');
    const buttonTexts = Array.from(buttons).map(b => b.textContent.trim()).filter(t => t);

    // Check if there's a "审阅" tab
    const hasReviewTab = tabTexts.some(t => t.includes('审阅'));

    // Look for any text containing "显示" or "模式"
    const allText = document.body.innerText;
    const hasDisplayMode = allText.includes('显示模式') || allText.includes('标记') || allText.includes('最终');

    return {
      tabTexts: tabTexts.slice(0, 20),
      buttonTexts: [...new Set(buttonTexts)].slice(0, 30),
      hasReviewTab,
      hasDisplayMode,
      url: window.location.href
    };
  });

  console.log('Current URL:', toolbarInfo.url);
  console.log('\nTabs found:', toolbarInfo.tabTexts);
  console.log('\nHas 审阅 tab:', toolbarInfo.hasReviewTab);
  console.log('Has 显示/标记/最终 text:', toolbarInfo.hasDisplayMode);

  // Click on 审阅 tab if exists
  if (toolbarInfo.hasReviewTab) {
    console.log('\nClicking 审阅 tab...');
    await page.click('text=审阅');
    await page.waitForTimeout(2000);

    // Get dropdown menu items
    const menuItems = await page.evaluate(() => {
      const menus = document.querySelectorAll('[role="menuitem"], .menu-item, .dropdown-item');
      return Array.from(menus).map(m => m.textContent.trim()).filter(t => t);
    });
    console.log('\nMenu items after clicking 审阅:', menuItems);
  }

  // Check OnlyOffice container content
  const containerInfo = await page.evaluate(() => {
    const container = document.querySelector('#onlyoffice-compare');
    if (!container) return { exists: false };

    const iframe = container.querySelector('iframe');
    return {
      exists: true,
      iframe: !!iframe,
      html: container.innerHTML.substring(0, 2000)
    };
  });

  console.log('\n=== Container Info ===');
  console.log('Container exists:', containerInfo.exists);
  if (containerInfo.exists) {
    console.log('Has iframe:', containerInfo.iframe);
    console.log('Container HTML:', containerInfo.html);
  }

  // Try to access iframe content
  if (containerInfo.iframe) {
    console.log('\nTrying to access iframe content...');
    await page.waitForTimeout(3000);

    const iframeContent = await page.evaluate(() => {
      try {
        const iframe = document.querySelector('#onlyoffice-compare iframe');
        if (!iframe) return { error: 'no iframe' };

        const iframeWin = iframe.contentWindow;
        const iframeDoc = iframeWin.document;

        // Find tabs
        const tabs = iframeDoc.querySelectorAll('[role="tab"], .tab-item, .exstrap-wrap > *');
        const tabTexts = Array.from(tabs).map(t => t.textContent.trim()).filter(t => t);

        return {
          title: iframeDoc.title,
          tabs: tabTexts,
          hasReviewTab: tabTexts.some(t => t.includes('审阅'))
        };
      } catch (e) {
        return { error: e.message, crossOrigin: true };
      }
    });

    console.log('\n=== Iframe Content ===');
    console.log(JSON.stringify(iframeContent, null, 2));
  }

  await browser.close();
})();
