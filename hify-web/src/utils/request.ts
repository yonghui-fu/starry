import axios from 'axios'
import { ElMessage } from 'element-plus'
import type { AxiosInstance, AxiosRequestConfig } from 'axios'
import type { Result } from '@/types'

const request: AxiosInstance = axios.create({
  baseURL: '/api',
  timeout: 60000
})

request.interceptors.request.use(
  (config) => {
    return config
  },
  (error) => {
    return Promise.reject(error)
  }
)

request.interceptors.response.use(
  (response) => {
    const res = response.data as Result
    if (res.code !== 200) {
      ElMessage.error(res.message || 'Request failed')
      return Promise.reject(new Error(res.message || 'Request failed'))
    }
    return res.data
  },
  (error) => {
    return Promise.reject(error)
  }
)

export const get = <T = any>(url: string, config?: AxiosRequestConfig): Promise<T> =>
  request.get<T>(url, config) as Promise<T>

export const post = <T = any>(url: string, data?: any, config?: AxiosRequestConfig): Promise<T> =>
  request.post<T>(url, data, config) as Promise<T>

export const put = <T = any>(url: string, data?: any, config?: AxiosRequestConfig): Promise<T> =>
  request.put<T>(url, data, config) as Promise<T>

export const del = <T = any>(url: string, config?: AxiosRequestConfig): Promise<T> =>
  request.delete<T>(url, config) as Promise<T>

export default request
