import request from './request'

export function uploadDocument(file, onProgress) {
  const formData = new FormData()
  formData.append('file', file)

  return request.post('/documents/upload', formData, {
    headers: {
      'Content-Type': 'multipart/form-data'
    },
    onUploadProgress: (progressEvent) => {
      if (onProgress && progressEvent.total) {
        const percent = Math.round((progressEvent.loaded * 100) / progressEvent.total)
        onProgress(percent)
      }
    }
  })
}

export function getDocuments() {
  return request.get('/documents')
}

export function getDocument(id) {
  return request.get(`/documents/${id}`)
}

export function deleteDocument(id) {
  return request.delete(`/documents/${id}`)
}

export function getEditorConfig(id) {
  return request.get(`/documents/${id}/editor-config`)
}

export async function downloadDocument(id, fileName) {
  const token = localStorage.getItem('token')
  const response = await fetch(`/api/documents/${id}/download`, {
    headers: {
      'Authorization': `Bearer ${token}`
    }
  })

  if (!response.ok) {
    throw new Error('Download failed')
  }

  const blob = await response.blob()
  const url = window.URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = fileName || 'document'
  document.body.appendChild(link)
  link.click()
  document.body.removeChild(link)
  window.URL.revokeObjectURL(url)
}

export function getDownloadUrl(id) {
  return `/api/documents/${id}/download`
}

export function getRevisedFile(id) {
  return request.get(`/documents/${id}/revised-file`)
}
