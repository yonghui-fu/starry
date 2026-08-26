<script setup lang="ts" generic="T extends Record<string, any>">
import { ref, watch } from 'vue'
import type { FormInstance, FormRules } from 'element-plus'

export interface FormDialogProps {
  title: string
  width?: string | number
  rules?: FormRules
}

withDefaults(defineProps<FormDialogProps>(), {
  width: '500px'
})

const emit = defineEmits<{
  (e: 'submit', data: T): void
}>()

const visible = defineModel<boolean>({ required: true })

const formRef = ref<FormInstance>()
const formData = ref<T>({} as T)
const loading = ref(false)
const isEdit = ref(false)

const open = (data?: T) => {
  if (data) {
    isEdit.value = true
    formData.value = { ...data }
  } else {
    isEdit.value = false
    formData.value = {} as T
  }
  formRef.value?.clearValidate()
}

const close = () => {
  visible.value = false
  formData.value = {} as T
  formRef.value?.resetFields()
}

const handleSubmit = async () => {
  if (!formRef.value) return
  await formRef.value.validate()
  loading.value = true
  try {
    emit('submit', formData.value)
  } finally {
    loading.value = false
  }
}

watch(visible, (val) => {
  if (!val) {
    formData.value = {} as T
    formRef.value?.resetFields()
  }
})

defineExpose({ open })
</script>

<template>
  <el-dialog v-model="visible" :title="title" :width="width" destroy-on-close>
    <el-form ref="formRef" :model="formData" :rules="rules" label-width="100px" label-position="right">
      <slot :form="formData" :is-edit="isEdit" />
    </el-form>
    <template #footer>
      <el-button @click="close">取消</el-button>
      <el-button type="primary" :loading="loading" @click="handleSubmit">确定</el-button>
    </template>
  </el-dialog>
</template>