import { describe, expect, it } from 'vitest'
import { useSingleFlight } from '../src/composables/useSingleFlight'

describe('提交中防重复触发', () => {
  it('在途期间 busy 为 true，第二次调用被跳过，结束后恢复', async () => {
    const { busy, run } = useSingleFlight()
    let release
    let calls = 0
    const first = run(() => {
      calls += 1
      return new Promise((resolve) => { release = resolve })
    })
    expect(busy.value).toBe(true)
    expect((await run(() => { calls += 1 })).skipped).toBe(true)
    expect(calls).toBe(1)

    release('ok')
    const result = await first
    expect(result).toEqual({ skipped: false, value: 'ok' })
    expect(busy.value).toBe(false)

    const third = await run(() => {
      calls += 1
      return 'again'
    })
    expect(third).toEqual({ skipped: false, value: 'again' })
    expect(calls).toBe(2)
  })

  it('任务抛错后锁也会释放，避免按钮永久不可用', async () => {
    const { busy, run } = useSingleFlight()
    await expect(run(async () => { throw new Error('boom') })).rejects.toThrow('boom')
    expect(busy.value).toBe(false)
    expect(await run(() => 'recovered')).toEqual({ skipped: false, value: 'recovered' })
  })
})
