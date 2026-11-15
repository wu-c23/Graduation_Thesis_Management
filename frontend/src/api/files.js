import http from './http'

/**
 * 文件下载需要携带 JWT，不能直接用 <a href>，先取 Blob 再触发浏览器保存。
 */
async function download(url, fileName, fallbackName) {
  const blob = await http.get(url, {
    responseType: 'blob',
    timeout: 60000
  })
  const objectUrl = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = objectUrl
  link.download = fileName || fallbackName
  document.body.appendChild(link)
  link.click()
  link.remove()
  window.setTimeout(() => URL.revokeObjectURL(objectUrl), 0)
}

export async function downloadArtifact(artifactId, fileName) {
  await download(`/files/${artifactId}`, fileName, '材料')
}

export async function downloadThesisDraft(draftId, fileName) {
  await download(`/files/thesis/${draftId}`, fileName, '论文稿件')
}
