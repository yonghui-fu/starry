import { ElMessage, MessageOptions } from 'element-plus'

const defaultOptions: MessageOptions = {
  duration: 3000,
  showClose: true
}

export const notifySuccess = (message: string, options?: MessageOptions) => {
  ElMessage.success({ ...defaultOptions, ...options, message })
}

export const notifyError = (message: string, options?: MessageOptions) => {
  ElMessage.error({ ...defaultOptions, ...options, message })
}

export const notifyWarning = (message: string, options?: MessageOptions) => {
  ElMessage.warning({ ...defaultOptions, ...options, message })
}