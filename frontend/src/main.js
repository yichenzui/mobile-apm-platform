import { createApp } from 'vue'
import { createPinia } from 'pinia'
import ElementPlus from 'element-plus'
// element-plus 2.4+ 起 dist 目录不再包含 index.css，样式统一从 theme-chalk 引入
// （旧写法 'element-plus/dist/index.css' 在新版本会导致 vite 构建失败、页面白屏）
import 'element-plus/theme-chalk/index.css'
import './styles/responsive.css'
import * as ElementPlusIconsVue from '@element-plus/icons-vue'
import App from './App.vue'
import router from './router'

const app = createApp(App)

// 注册所有图标
for (const [key, component] of Object.entries(ElementPlusIconsVue)) {
  app.component(key, component)
}

app.use(createPinia())
app.use(router)
app.use(ElementPlus)

app.mount('#app')
