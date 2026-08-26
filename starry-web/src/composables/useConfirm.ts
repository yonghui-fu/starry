import { ElMessageBox } from 'element-plus'
import { notifySuccess } from '@/utils/notify'

export function useConfirm() {
  const confirm = <T>(
    message: string,
    api: () => Promise<T>
  ): Promise<T> => {
    return ElMessageBox.confirm(message, '确认', {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      type: 'warning'
    })
      .then(async () => {
        const result = await api()
        notifySuccess('操作成功')
        return result
      })
      .catch(() => {
        throw new Error('cancel')
      })
  }

  return { confirm }
}
