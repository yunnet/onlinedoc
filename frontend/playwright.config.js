import { defineConfig } from '@playwright/test'

// Bypass HTTP proxy for test target
process.env.NO_PROXY = (process.env.NO_PROXY || '') + ',192.168.100.170'
process.env.no_proxy = (process.env.no_proxy || '') + ',192.168.100.170'

export default defineConfig({
  testDir: './tests/e2e',
  timeout: 60000,
  expect: {
    timeout: 10000
  },
  fullyParallel: false,
  workers: 1,
  retries: 0,
  reporter: 'html',
  use: {
    baseURL: 'http://192.168.100.170:18080',
    trace: 'on-first-retry',
    screenshot: 'only-on-failure',
    video: 'retain-on-failure',
    locale: 'zh-CN'
  },
  projects: [
    {
      name: 'chromium',
      use: { browserName: 'chromium' }
    }
  ]
})
