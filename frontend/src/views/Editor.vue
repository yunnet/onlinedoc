<template>
  <div class="editor-container">
    <div class="editor-header">
      <el-button @click="goBack" :icon="ArrowLeft">返回</el-button>
      <span class="document-title">{{ documentInfo?.originalFileName }}</span>
    </div>

    <div v-if="loading" class="editor-loading">
      <el-icon class="is-loading" :size="48"><Loading /></el-icon>
      <p>正在加载文档...</p>
    </div>

    <div v-else-if="error" class="editor-error">
      <el-result icon="error" :title="error">
        <template #extra>
          <el-button type="primary" @click="goBack">返回文档列表</el-button>
        </template>
      </el-result>
    </div>

    <div v-else id="onlyoffice-editor" class="editor-content"></div>
  </div>
</template>

<script setup>
import { ref, onMounted, onUnmounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowLeft, Loading } from '@element-plus/icons-vue'
import { getDocument, getEditorConfig } from '@/api/document'

const route = useRoute()
const router = useRouter()

const loading = ref(true)
const error = ref(null)
const documentInfo = ref(null)
const editorConfig = ref(null)
let docEditor = null

onMounted(async () => {
  await initEditor()
})

onUnmounted(() => {
  if (docEditor) {
    docEditor.destroyEditor()
  }
})

async function initEditor() {
  const documentId = route.params.id

  try {
    // Get document info
    const docRes = await getDocument(documentId)
    if (docRes.code !== 200 || !docRes.data) {
      error.value = '文档不存在'
      loading.value = false
      return
    }
    documentInfo.value = docRes.data

    // Get editor config
    const configRes = await getEditorConfig(documentId)
    if (configRes.code !== 200 || !configRes.data) {
      error.value = '获取编辑器配置失败'
      loading.value = false
      return
    }
    editorConfig.value = configRes.data

    // Load OnlyOffice API script
    await loadOnlyOfficeScript(editorConfig.value.documentServerUrl)

    // Set loading to false first so the editor container is rendered
    loading.value = false

    // Wait for next tick to ensure DOM is updated
    await new Promise(resolve => setTimeout(resolve, 0))

    // Initialize editor
    initOnlyOfficeEditor()
  } catch (err) {
    console.error('Failed to init editor', err)
    error.value = '加载编辑器失败: ' + (err.message || '未知错误')
    loading.value = false
  }
}

function loadOnlyOfficeScript(serverUrl) {
  return new Promise((resolve, reject) => {
    // Check if already loaded
    if (window.DocsAPI) {
      resolve()
      return
    }

    const script = document.createElement('script')
    script.src = `${serverUrl}/web-apps/apps/api/documents/api.js`
    script.async = true
    script.onload = resolve
    script.onerror = () => reject(new Error('无法加载 OnlyOffice API'))
    document.head.appendChild(script)
  })
}

function initOnlyOfficeEditor() {
  const config = editorConfig.value

  const editorOptions = {
    document: config.document,
    documentType: config.documentType,
    editorConfig: config.editorConfig,
    token: config.token,
    type: 'desktop',
    height: '100%',
    width: '100%',
    events: {
      onReady: () => {
        console.log('OnlyOffice editor is ready')
      },
      onDocumentStateChange: (event) => {
        console.log('Document state changed:', event.data)
      },
      onError: (event) => {
        console.error('OnlyOffice editor error:', event.data)
      },
      onWarning: (event) => {
        console.warn('OnlyOffice editor warning:', event.data)
      }
    }
  }

  console.log('Initializing OnlyOffice editor with config:', editorOptions)
  docEditor = new window.DocsAPI.DocEditor('onlyoffice-editor', editorOptions)
}

function goBack() {
  router.push('/documents')
}
</script>

<style scoped lang="scss">
.editor-container {
  display: flex;
  flex-direction: column;
  height: 100vh;
  background: #f5f5f5;
}

.editor-header {
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 12px 24px;
  background: #fff;
  border-bottom: 1px solid #e8e8e8;

  .document-title {
    font-size: 16px;
    font-weight: 500;
  }
}

.editor-loading,
.editor-error {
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

.editor-content {
  flex: 1;
}

@keyframes rotate {
  from {
    transform: rotate(0deg);
  }
  to {
    transform: rotate(360deg);
  }
}
</style>
