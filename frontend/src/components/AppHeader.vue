<template>
  <header class="page-header">
    <div>
      <h1>{{ title }}</h1>
      <p v-if="subtitle" class="subtitle">{{ subtitle }}</p>
    </div>
    <div class="header-actions">
      <el-tag :type="roleTagType" effect="plain">{{ roleLabel(role) }}</el-tag>
      <span class="user-name">{{ userName }}</span>
      <el-button @click="emit('logout')">退出登录</el-button>
    </div>
  </header>
</template>

<script setup>
import { computed } from 'vue'
import { roleLabel } from '../auth/session'

const props = defineProps({
  title: { type: String, required: true },
  subtitle: { type: String, default: '' },
  role: { type: String, required: true },
  userName: { type: String, default: '' }
})
const emit = defineEmits(['logout'])

const roleTagType = computed(() => {
  if (props.role === 'ADVISOR') return 'warning'
  if (props.role === 'ADMIN') return 'danger'
  return 'success'
})
</script>

<style scoped>
.header-actions {
  display: flex;
  align-items: center;
  gap: 10px;
}

.user-name {
  color: #42526a;
  font-size: 13px;
}
</style>
