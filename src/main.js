import { createApp } from 'vue';
import App from './App.vue';
import router from './router/index.js';
import revealDirective, { revealRowsDirective } from './composables/scrollReveal.js';
import countUpDirective from './composables/countUp.js';
import './index.css';
import './styles/admin-shell.css';

const app = createApp(App);
app.use(router);
app.directive('reveal', revealDirective);
app.directive('reveal-rows', revealRowsDirective);
app.directive('count-up', countUpDirective);

router.isReady().then(() => {
  app.mount('#app');
});
