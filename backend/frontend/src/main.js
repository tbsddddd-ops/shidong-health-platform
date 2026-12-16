import Vue from 'vue'
import './plugins/element'
import App from './App.vue'
import router from './router'
import PageIntro from './components/PageIntro.vue'
import './styles/global.css'

Vue.config.productionTip = false
Vue.component('PageIntro', PageIntro)

new Vue({
  router,
  render: h => h(App)
}).$mount('#app')
