import { ref } from 'vue'

/**
 * 同一个动作只允许一个请求在途；重复点击返回 { skipped: true }，不会再次执行任务。
 */
export function useSingleFlight() {
  const busy = ref(false)

  async function run(task) {
    if (busy.value) return { skipped: true }
    busy.value = true
    try {
      return { skipped: false, value: await task() }
    } finally {
      busy.value = false
    }
  }

  return { busy, run }
}
