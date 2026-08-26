import { ref } from 'vue'

export interface UseRequestOptions<T> {
  onSuccess?: (data: T) => void
  onError?: (error: Error) => void
}

export function useRequest<T = any>(
  api: () => Promise<T>,
  options?: UseRequestOptions<T>
) {
  const data = ref<T | null>(null)
  const loading = ref(false)
  const error = ref<Error | null>(null)

  const execute = async () => {
    loading.value = true
    error.value = null
    try {
      const result = await api()
      data.value = result
      options?.onSuccess?.(result)
      return result
    } catch (e) {
      error.value = e as Error
      options?.onError?.(e as Error)
      throw e
    } finally {
      loading.value = false
    }
  }

  return { data, loading, error, execute }
}