<template>
  <el-container class="layout-container">
    <el-header class="layout-header">
      <div class="header-left">
        <h1 class="logo">在线文档编辑系统</h1>
      </div>
      <div class="header-right">
        <el-tooltip :content="`构建时间：${buildTime}`" placement="bottom">
          <span class="version-badge">v{{ version }}</span>
        </el-tooltip>
        <span class="username">
          <el-icon><User /></el-icon>
          {{ userStore.username }}
        </span>
        <el-button type="text" @click="handleLogout">
          <el-icon><SwitchButton /></el-icon>
          退出
        </el-button>
      </div>
    </el-header>
    <el-main class="layout-main">
      <router-view />
    </el-main>
  </el-container>
</template>

<script setup>
import { useRouter } from 'vue-router'
import { useUserStore } from '@/stores/user'

const router = useRouter()
const userStore = useUserStore()

const version = __APP_VERSION__
const buildTime = __APP_BUILD_TIME__

function handleLogout() {
  userStore.logout()
  router.push('/login')
}
</script>

<style scoped lang="scss">
.layout-container {
  height: 100vh;
}

.layout-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  background: #fff;
  border-bottom: 1px solid #e8e8e8;
  padding: 0 24px;
  box-shadow: 0 1px 4px rgba(0, 21, 41, 0.08);
}

.header-left {
  .logo {
    margin: 0;
    font-size: 20px;
    font-weight: 500;
    color: #333;
  }
}

.header-right {
  display: flex;
  align-items: center;
  gap: 16px;

  .username {
    display: flex;
    align-items: center;
    gap: 4px;
    color: #666;
  }

  .version-badge {
    font-size: 12px;
    color: #aaa;
    font-family: monospace;
    cursor: default;
    user-select: none;
  }
}

.layout-main {
  background: #f5f7fa;
  padding: 24px;
}
</style>
