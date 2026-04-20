<template>
  <div class="documents-container">
    <div class="documents-header">
      <h2>我的文档v1</h2>
      <div class="header-actions">
        <el-button
          type="success"
          :disabled="selectedDocs.length !== 2"
          @click="handleCompare"
        >
          <el-icon><ScaleToOriginal /></el-icon>
          比较文档
          <span v-if="selectedDocs.length === 1">（① {{ selectedDocs[0].originalFileName }}，请选第2份）</span>
          <span v-else-if="selectedDocs.length === 2">（① {{ selectedDocs[0].originalFileName }} → ② {{ selectedDocs[1].originalFileName }}）</span>
        </el-button>
        <el-upload
        ref="uploadRef"
        :show-file-list="false"
        :before-upload="beforeUpload"
        :http-request="handleUpload"
        accept=".doc,.docx,.xls,.xlsx,.ppt,.pptx,.pdf,.odt,.ods,.odp,.rtf,.csv"
      >
        <el-button type="primary" :loading="uploading">
          <el-icon><Upload /></el-icon>
          上传文档
        </el-button>
      </el-upload>
      </div>
    </div>

    <div class="upload-progress" v-if="uploading">
      <el-progress :percentage="uploadProgress" :status="uploadProgress === 100 ? 'success' : ''" />
    </div>

    <el-table
      v-loading="loading"
      :data="documents"
      stripe
      style="width: 100%"
      @selection-change="handleSelectionChange"
    >
      <el-table-column type="selection" width="55" :selectable="isSelectable" />
      <el-table-column prop="originalFileName" label="文件名" min-width="200">
        <template #default="{ row }">
          <div class="file-name">
            <el-icon :size="20" :color="getFileIconColor(row.documentType)">
              <component :is="getFileIcon(row.documentType)" />
            </el-icon>
            <span>{{ row.originalFileName }}</span>
          </div>
        </template>
      </el-table-column>
      <el-table-column prop="documentType" label="类型" width="100">
        <template #default="{ row }">
          <el-tag :type="getDocTypeTag(row.documentType)" size="small">
            {{ getDocTypeName(row.documentType) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="fileSize" label="大小" width="120">
        <template #default="{ row }">
          {{ formatFileSize(row.fileSize) }}
        </template>
      </el-table-column>
      <el-table-column prop="createdAt" label="上传时间" width="180">
        <template #default="{ row }">
          {{ formatDateTime(row.createdAt) }}
        </template>
      </el-table-column>
      <el-table-column prop="createdBy" label="上传者" width="120" />
      <el-table-column label="操作" width="200" fixed="right">
        <template #default="{ row }">
          <el-button
            type="primary"
            link
            @click="openEditor(row)"
            v-if="row.documentType !== 'pdf'"
          >
            <el-icon><Edit /></el-icon>
            编辑
          </el-button>
          <el-button
            type="primary"
            link
            @click="openEditor(row)"
            v-else
          >
            <el-icon><View /></el-icon>
            查看
          </el-button>
          <el-button type="primary" link @click="handleDownload(row)">
            <el-icon><Download /></el-icon>
            下载
          </el-button>
          <el-popconfirm
            title="确定要删除这个文档吗？"
            @confirm="handleDelete(row)"
          >
            <template #reference>
              <el-button type="danger" link>
                <el-icon><Delete /></el-icon>
                删除
              </el-button>
            </template>
          </el-popconfirm>
        </template>
      </el-table-column>
    </el-table>

    <el-empty v-if="!loading && documents.length === 0" description="暂无文档">
      <el-button type="primary" @click="() => uploadRef?.click()">上传文档</el-button>
    </el-empty>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { getDocuments, uploadDocument, deleteDocument, downloadDocument } from '@/api/document'
import { ScaleToOriginal } from '@element-plus/icons-vue'

const router = useRouter()

const loading = ref(false)
const uploading = ref(false)
const uploadProgress = ref(0)
const documents = ref([])
const uploadRef = ref(null)
const selectedDocs = ref([])

onMounted(() => {
  fetchDocuments()
})

async function fetchDocuments() {
  loading.value = true
  try {
    const res = await getDocuments()
    if (res.code === 200) {
      documents.value = res.data || []
    }
  } catch (error) {
    console.error('Failed to fetch documents', error)
  } finally {
    loading.value = false
  }
}

function handleSelectionChange(selection) {
  if (selection.length === 0) {
    selectedDocs.value = []
    return
  }
  // 检测新增项，保留点击顺序
  const added = selection.find(row => !selectedDocs.value.includes(row))
  if (added) {
    const next = [...selectedDocs.value, added]
    // 超过2个时保留最近选的2个
    selectedDocs.value = next.slice(-2)
  } else {
    // 检测移除项
    selectedDocs.value = selectedDocs.value.filter(row => selection.includes(row))
  }
}

function isSelectable(row) {
  // Only word/cell/slide types support comparison; pdf is excluded
  return row.documentType === 'word'
}

function handleCompare() {
  if (selectedDocs.value.length !== 2) return
  const [doc1, doc2] = selectedDocs.value
  if (doc1.documentType !== doc2.documentType) {
    ElMessage.warning('只能比较相同类型的文档（如两个 Word 文档）')
    return
  }
  router.push({
    path: '/compare',
    query: {
      id1: doc1.id,
      id2: doc2.id,
      name1: doc1.originalFileName,
      name2: doc2.originalFileName
    }
  })
}

function beforeUpload(file) {
  const maxSize = 100 * 1024 * 1024 // 100MB
  if (file.size > maxSize) {
    ElMessage.error('文件大小不能超过 100MB')
    return false
  }
  return true
}

async function handleUpload({ file }) {
  uploading.value = true
  uploadProgress.value = 0

  try {
    const res = await uploadDocument(file, (percent) => {
      uploadProgress.value = percent
    })

    if (res.code === 200) {
      ElMessage.success('上传成功')
      fetchDocuments()
    } else {
      ElMessage.error(res.message || '上传失败')
    }
  } catch (error) {
    ElMessage.error('上传失败')
  } finally {
    uploading.value = false
    uploadProgress.value = 0
  }
}

function openEditor(doc) {
  router.push(`/editor/${doc.id}`)
}

async function handleDownload(doc) {
  try {
    await downloadDocument(doc.id, doc.originalFileName)
    ElMessage.success('下载成功')
  } catch (error) {
    console.error('Download failed:', error)
    ElMessage.error('下载失败')
  }
}

async function handleDelete(doc) {
  try {
    const res = await deleteDocument(doc.id)
    if (res.code === 200) {
      ElMessage.success('删除成功')
      fetchDocuments()
    } else {
      ElMessage.error(res.message || '删除失败')
    }
  } catch (error) {
    ElMessage.error('删除失败')
  }
}

function getFileIcon(type) {
  switch (type) {
    case 'word':
      return 'Document'
    case 'cell':
      return 'Grid'
    case 'slide':
      return 'Monitor'
    case 'pdf':
      return 'Reading'
    default:
      return 'Document'
  }
}

function getFileIconColor(type) {
  switch (type) {
    case 'word':
      return '#2b579a'
    case 'cell':
      return '#217346'
    case 'slide':
      return '#d24726'
    case 'pdf':
      return '#f40f02'
    default:
      return '#909399'
  }
}

function getDocTypeName(type) {
  switch (type) {
    case 'word':
      return '文档'
    case 'cell':
      return '表格'
    case 'slide':
      return '演示'
    case 'pdf':
      return 'PDF'
    default:
      return '其他'
  }
}

function getDocTypeTag(type) {
  switch (type) {
    case 'word':
      return 'primary'
    case 'cell':
      return 'success'
    case 'slide':
      return 'warning'
    case 'pdf':
      return 'danger'
    default:
      return 'info'
  }
}

function formatFileSize(bytes) {
  if (!bytes) return '0 B'
  const units = ['B', 'KB', 'MB', 'GB']
  let unitIndex = 0
  let size = bytes
  while (size >= 1024 && unitIndex < units.length - 1) {
    size /= 1024
    unitIndex++
  }
  return `${size.toFixed(1)} ${units[unitIndex]}`
}

function formatDateTime(dateStr) {
  if (!dateStr) return ''
  const date = new Date(dateStr)
  return date.toLocaleString('zh-CN', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit'
  })
}
</script>

<style scoped lang="scss">
.documents-container {
  background: #fff;
  padding: 24px;
  border-radius: 4px;
}

.documents-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 24px;

  h2 {
    margin: 0;
    font-size: 20px;
    font-weight: 500;
  }
}

.header-actions {
  display: flex;
  gap: 12px;
  align-items: center;
}

.upload-progress {
  margin-bottom: 16px;
}

.file-name {
  display: flex;
  align-items: center;
  gap: 8px;
}
</style>
