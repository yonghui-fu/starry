import { marked } from 'marked'

// 配置 marked
marked.setOptions({
  breaks: true,
  gfm: true
})

/**
 * 渲染消息内容（含 think 标签处理）。
 * - <think> 标签内容渲染为灰色小字（不折叠）
 * - 其他内容正常渲染 markdown
 */
export const renderMessageWithThink = (content: string): string => {
  if (!content) return ''

  const thinkRegex = /<think>([\s\S]*?)<\/think>/g
  const parts: string[] = []
  let lastIndex = 0
  let match

  while ((match = thinkRegex.exec(content)) !== null) {
    // think 标签之前的内容（正常 markdown）
    if (match.index > lastIndex) {
      const before = content.slice(lastIndex, match.index)
      parts.push(`<div class="message-text">${marked.parse(before) as string}</div>`)
    }

    // think 标签内容（灰色小字，不折叠）
    const thinkContent = match[1].trim()
    if (thinkContent) {
      parts.push(`<div class="think-text">${thinkContent}</div>`)
    }

    lastIndex = match.index + match[0].length
  }

  // 剩余内容（正常 markdown）
  if (lastIndex < content.length) {
    const after = content.slice(lastIndex)
    parts.push(`<div class="message-text">${marked.parse(after) as string}</div>`)
  }

  return parts.join('')
}

/**
 * 简单渲染 markdown（不含 think 处理）
 */
export const renderMarkdown = (content: string): string => {
  if (!content) return ''
  return marked.parse(content) as string
}
