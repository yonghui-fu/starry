import { get } from '@/utils/request'

export const getHealth = () => get('/v1/health')