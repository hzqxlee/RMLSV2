<script>
import { useAuthStore } from './stores/auth'

export default {
  onLaunch() {
    // 冷启动时若无 token → 跳登录
    const auth = useAuthStore()
    auth.hydrate()
    if (!auth.isLoggedIn) {
      uni.reLaunch({ url: '/pages/login/index' })
    }
  },
}
</script>

<style>
/* 全局字号 + 色板 */
page {
  background: #f5f7fa;
  color: #1f2d3d;
  font-size: 28rpx;
  font-family: -apple-system, "PingFang SC", "Microsoft YaHei", sans-serif;
}
</style>
