<script>
import { useAuthStore } from './stores/auth'
import { startLocationReporter, onAppForeground, onAppBackground } from './utils/locationReporter'

export default {
  onLaunch() {
    const auth = useAuthStore()
    auth.hydrate()
    if (!auth.isLoggedIn) {
      uni.reLaunch({ url: '/pages/login/index' })
    } else if (auth.isEngineer) {
      // 工程师角色启动 GPS 位置上报
      startLocationReporter()
    }
  },
  onShow() {
    onAppForeground()
  },
  onHide() {
    onAppBackground()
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
