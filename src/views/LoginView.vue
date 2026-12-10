<template>
  <div class="login-shell">

    <div class="login-deco" aria-hidden="true"></div>

    <aside class="login-hero">

      <div class="login-hero-brand">
        <div class="login-logo">
          <GraduationCap class="login-logo-icon" />
        </div>
        <div>
          <div class="login-brand">云舒艺境</div>
          <div class="login-hero-tagline">企业员工培训与考核平台</div>
        </div>
      </div>

      <div class="login-hero-body">
        <h1 class="login-hero-title">从上课到拿证，<br />一条记录跟到底</h1>

        <p class="login-hero-lead">
          课时进度、考试成绩、考勤打卡和证书签发都落在同一份学习档案里，员工和培训管理员看到的是同一套数据。
        </p>

        <dl class="login-chain">
          <div v-for="step in chainSteps" :key="step.term" class="login-chain-row">
            <dt class="login-chain-term">{{ step.term }}</dt>
            <dd class="login-chain-desc">{{ step.desc }}</dd>
          </div>
        </dl>
      </div>

      <div class="login-hero-footer">
        <span class="login-hero-note">部署在企业内网，账号由培训管理员统一发放</span>
      </div>
    </aside>

    <main class="login-main">
      <div class="login-card">

        <div class="login-fade login-mobile" style="--d:.05s">
          <div class="login-logo login-logo-sm">
            <GraduationCap class="login-logo-icon" />
          </div>
          <div>
            <div class="login-brand login-brand-sm">云舒艺境</div>
            <div class="login-mobile-tagline">企业员工培训与考核平台</div>
          </div>
        </div>

        <div class="login-fade login-switch" style="--d:.1s">
          <div class="login-tab-bar">
            <button
              v-for="tab in tabs" :key="tab.key"
              type="button" @click="activeTab = tab.key"
              class="login-tab"
              :class="{ 'login-tab-active': activeTab === tab.key }"
            >
              <span v-if="activeTab === tab.key" class="login-tab-bg"></span>
              {{ tab.label }}
            </button>
          </div>
          <div class="login-session">
            <span class="login-session-dot"></span>
            <span class="login-session-text">
              内网通道已建立
            </span>
          </div>
        </div>

        <div class="login-fade login-intro" style="--d:.16s">
          <div class="login-intro-accent"></div>
          <h2 class="login-intro-title">
            {{ activeTab === 'login' ? '欢迎回到培训工作台' : '创建培训账号' }}
          </h2>
          <p class="login-intro-desc">
            {{ activeTab === 'login' ? '请输入企业工号与密码，继续你的学习进度。' : '填写以下信息，加入企业人才培养体系。' }}
          </p>
        </div>

        <form v-if="activeTab === 'login'" class="login-form" @submit.prevent="handleSubmit" novalidate>

          <div class="login-fade" style="--d:.22s">
            <label class="login-label">企业工号</label>
            <div class="login-input" :class="loginErrors.employeeId ? 'login-input-error' : ''">
              <User class="login-input-icon" />
              <input
                v-model.trim="employeeId"
                @input="clearLoginError('employeeId')"
                type="text"
                name="employeeId"
                autocomplete="username"
                autocapitalize="off"
                spellcheck="false"
                placeholder="YS-2024098"
                class="login-input-field login-input-field-mono"
                :aria-invalid="Boolean(loginErrors.employeeId)"
                aria-describedby="login-err-employeeId"
              />
            </div>
            <p v-if="loginErrors.employeeId" id="login-err-employeeId" class="login-error">
              {{ loginErrors.employeeId }}
            </p>
          </div>

          <div class="login-fade" style="--d:.28s">
            <div class="login-field-head">
              <label class="login-label">登录密码</label>
              <a href="#forgot" class="login-link" @click.prevent="handleForgot">忘记密码？</a>
            </div>
            <div class="login-input login-input-spaced" :class="loginErrors.password ? 'login-input-error' : ''">
              <Lock class="login-input-icon" />
              <input
                :type="showPassword ? 'text' : 'password'"
                v-model="password"
                @input="clearLoginError('password')"
                name="password"
                autocomplete="current-password"
                placeholder="请输入登录密码"
                class="login-input-field"
                :aria-invalid="Boolean(loginErrors.password)"
                aria-describedby="login-err-password"
              />
              <button type="button" class="login-input-toggle" @click="showPassword = !showPassword" aria-label="切换密码可见性">
                <Eye v-if="showPassword" class="login-input-toggle-icon" />
                <EyeOff v-else class="login-input-toggle-icon" />
              </button>
            </div>
            <p v-if="loginErrors.password" id="login-err-password" class="login-error">
              {{ loginErrors.password }}
            </p>
          </div>

          <div class="login-fade" style="--d:.34s">
            <div class="login-field-head">
              <span class="login-label">拖动滑块完成验证</span>
              <span class="login-slider-state" :class="{ 'login-slider-state-verified': sliderVerified }">
                {{ sliderVerified ? '已通过' : '待验证' }}
              </span>
            </div>

            <div
              ref="sliderRef"
              class="login-slider-track"
              :class="{
                'login-slider-track-verified': sliderVerified,
                'login-slider-track-dragging': dragging,
                'login-slider-track-error': loginErrors.slider && !sliderVerified
              }"
              @pointerdown="startDrag"
            >
              <div class="login-slider-progress" :style="{ width: sliderVerified ? '100%' : (sliderPosition ? `${sliderPosition + HANDLE_SIZE + SLIDER_INSET}px` : '0px') }"></div>

              <span class="login-slider-hint">
                {{ sliderVerified ? '验证通过，安全信标就绪' : '按住滑块，拖动到最右端' }}
              </span>

              <div
                class="login-slider-handle"
                :class="sliderVerified ? 'login-slider-handle-success' : ''"
                :style="{ transform: `translateX(${sliderPosition}px)` }"
              >
                <Check v-if="sliderVerified" class="login-slider-handle-icon" />
                <ChevronsRight v-else class="login-slider-handle-icon" />
              </div>
            </div>
            <p v-if="loginErrors.slider && !sliderVerified" class="login-error">
              {{ loginErrors.slider }}
            </p>
          </div>

          <div class="login-fade" style="--d:.4s">
            <p v-if="loginErrors.form" class="login-error login-error-form">{{ loginErrors.form }}</p>
            <button type="submit" class="login-submit">
              <span>立即登录并开启学习</span>
              <ArrowRight class="login-submit-icon" />
            </button>
          </div>
        </form>

        <form v-else class="login-form login-form-register" @submit.prevent="handleRegister" novalidate>
          <div v-for="f in registerFields" :key="f.key" class="login-fade" :style="{ '--d': `${0.22 + f.order * 0.05}s` }">
            <label class="login-label">{{ f.label }}</label>
            <div class="login-input login-input-spaced" :class="registerErrors[f.key] ? 'login-input-error' : ''">
              <component :is="f.icon" class="login-input-icon" />
              <input
                v-model.trim="f.model.value" @input="clearRegisterError(f.key)"
                :type="f.type === 'password' ? (registerPasswordVisible[f.key] ? 'text' : 'password') : f.type"
                :placeholder="f.placeholder" :autocomplete="f.autocomplete"
                :aria-invalid="Boolean(registerErrors[f.key])" :aria-describedby="`reg-err-${f.key}`"
                class="login-input-field" :class="f.key === 'employeeId' ? 'login-input-field-mono' : ''"
              />
              <button
                v-if="f.type === 'password'"
                type="button"
                class="login-input-toggle"
                :aria-label="registerPasswordVisible[f.key] ? '隐藏密码' : '显示密码'"
                @click="toggleRegisterPassword(f.key)"
              >
                <Eye v-if="registerPasswordVisible[f.key]" class="login-input-toggle-icon" />
                <EyeOff v-else class="login-input-toggle-icon" />
              </button>
            </div>
            <p v-if="registerErrors[f.key]" :id="`reg-err-${f.key}`" class="login-field-error">
              {{ registerErrors[f.key] }}
            </p>
          </div>

          <div class="login-fade" style="--d:.5s">
            <button type="submit" class="login-submit">
              <span>注册并进入学习</span>
              <ArrowRight class="login-submit-icon" />
            </button>
          </div>
        </form>

        <div class="login-fade login-footer" style="--d:.56s">
          <div class="login-footer-meta">
            <span class="login-footer-copyright">© 2026 云舒艺境 LMS</span>
            <span class="login-footer-links">
              <a href="#privacy" class="login-footer-link" @click.prevent>隐私策略</a>
              <span class="login-footer-sep"></span>
              <a href="#help" class="login-footer-link" @click.prevent>使用帮助</a>
            </span>
          </div>
        </div>

      </div>
    </main>
  </div>
</template>

<script setup>
import { ref, computed, onBeforeUnmount } from 'vue';
import {
  GraduationCap, ShieldCheck,
  Eye, EyeOff, ArrowRight, Check, ChevronsRight,
  Lock, User, Gauge, KeyRound
} from 'lucide-vue-next';
import { useToast } from '../composables/useToast.js';
import { login as loginApi, register as registerApi } from '../api/index.js';

const emit = defineEmits(['login-success']);

const tabs = [
  { key: 'login', label: '登录' },
  { key: 'register', label: '注册' }
];
const activeTab = ref('login');

const chainSteps = [
  { term: '课程', desc: '课时按秒记进度，换设备接着上次的位置继续' },
  { term: '考核', desc: '答案逐题保存，断网或换窗口不会丢；限时到点自动收卷' },
  { term: '考勤', desc: '每日打卡与培训假审批共用一份日历' },
  { term: '证书', desc: '考试通过且学时达标后按模板签发，带编号可核验' }
];

// 不预填演示账号，等于把可用账号摊在登录页上
const employeeId = ref('');
const password = ref('');
const showPassword = ref(false);

const loginErrors = ref({});
const { show: showToast } = useToast();

const clearLoginError = (field) => {
  if (!loginErrors.value[field]) return;
  const { [field]: _drop, ...rest } = loginErrors.value;
  loginErrors.value = rest;
};

const HANDLE_SIZE = 40;
const SLIDER_INSET = 3;
const sliderVerified = ref(false);
const sliderPosition = ref(0);
const sliderRef = ref(null);
const dragging = ref(false);

const maxOffset = () => {
  const el = sliderRef.value;
  return el ? el.clientWidth - HANDLE_SIZE - SLIDER_INSET * 2 : 260;
};

const startDrag = (e) => {
  if (sliderVerified.value) return;
  dragging.value = true;
  window.addEventListener('pointermove', onDrag);
  window.addEventListener('pointerup', stopDrag);
  window.addEventListener('pointercancel', stopDrag);
  onDrag(e);
};

const onDrag = (e) => {
  if (!dragging.value || sliderVerified.value) return;
  const el = sliderRef.value;
  if (!el) return;
  const rect = el.getBoundingClientRect();
  const max = maxOffset();
  const pos = Math.min(Math.max(e.clientX - rect.left - SLIDER_INSET - HANDLE_SIZE / 2, 0), max);
  sliderPosition.value = pos;
  if (pos >= max - 6) {
    sliderVerified.value = true;
    sliderPosition.value = max;
    clearLoginError('slider');
    stopDrag();
  }
};

const stopDrag = () => {
  if (!sliderVerified.value) sliderPosition.value = 0;
  dragging.value = false;
  window.removeEventListener('pointermove', onDrag);
  window.removeEventListener('pointerup', stopDrag);
  window.removeEventListener('pointercancel', stopDrag);
};

onBeforeUnmount(stopDrag);

const registerName = ref('');
const registerEmployeeId = ref('');
const registerPassword = ref('');
const confirmPassword = ref('');
const registerErrors = ref({});
const registerPasswordVisible = ref({ password: false, confirmPassword: false });

const toggleRegisterPassword = (key) => {
  registerPasswordVisible.value[key] = !registerPasswordVisible.value[key];
};

const registerFields = computed(() => [
  { key: 'name', order: 0, label: 'Name · 姓名', type: 'text', placeholder: '请输入姓名', autocomplete: 'name', icon: User, model: registerName },
  { key: 'employeeId', order: 1, label: '企业工号', type: 'text', placeholder: '请输入企业工号', autocomplete: 'off', icon: Gauge, model: registerEmployeeId },
  { key: 'password', order: 2, label: '设置密码', type: 'password', placeholder: '至少 6 位', autocomplete: 'new-password', icon: KeyRound, model: registerPassword },
  { key: 'confirmPassword', order: 3, label: '确认密码', type: 'password', placeholder: '请再次输入密码', autocomplete: 'new-password', icon: ShieldCheck, model: confirmPassword }
]);

const clearRegisterError = (field) => {
  if (!registerErrors.value[field]) return;
  const { [field]: _drop, ...rest } = registerErrors.value;
  registerErrors.value = rest;
};

const submitting = ref(false);

const handleSubmit = async () => {
  const errors = {};
  if (!employeeId.value) errors.employeeId = '请输入企业工号。';
  if (!password.value) errors.password = '请输入登录密码。';
  if (!sliderVerified.value) errors.slider = '请先完成滑块安全验证。';

  loginErrors.value = errors;
  if (Object.keys(errors).length) return;
  if (submitting.value) return;

  submitting.value = true;
  try {
    const result = await loginApi(employeeId.value, password.value);
    emit('login-success', {
      token: result.token,
      refreshToken: result.refreshToken,
      user: result.user,
      employeeId: result.user?.employeeId || employeeId.value,
// 口令对但失败次数超预算时后端下发的提示，带到主界面显示
      securityNotice: result.securityNotice || '',
    });
  } catch (error) {
// 只有凭证不对才算密码错误，0/5xx/429 都不挂到密码框
    const status = Number(error?.status ?? error?.code);
    const credentialError = status === 400 || status === 401 || status === 403;
    const message = error?.message || '登录失败，请稍后重试。';
    loginErrors.value = credentialError ? { password: message } : { form: message };
    showToast(message, 'error');
  } finally {
    submitting.value = false;
  }
};

const handleForgot = () => {
  showToast('请联系企业 IT 运维部工单重置密码', 'info');
};

const handleRegister = async () => {
  const errors = {};
  if (!registerName.value) errors.name = '请输入姓名。';
  if (!registerEmployeeId.value) errors.employeeId = '请输入企业工号。';
  if (!registerPassword.value) {
    errors.password = '请设置密码。';
  } else if (registerPassword.value.length < 6) {
    errors.password = '密码至少需要 6 位。';
  }
  if (!confirmPassword.value) {
    errors.confirmPassword = '请再次输入密码。';
  } else if (registerPassword.value !== confirmPassword.value) {
    errors.confirmPassword = '两次输入的密码不一致。';
  }

  registerErrors.value = errors;
  if (Object.keys(errors).length) return;
  if (submitting.value) return;

  submitting.value = true;
  try {
    await registerApi({
      name: registerName.value,
      employeeNo: registerEmployeeId.value,
      password: registerPassword.value,
    });
    const result = await loginApi(registerEmployeeId.value, registerPassword.value);
    showToast('注册成功，已自动登录', 'success');
    emit('login-success', {
      token: result.token,
      refreshToken: result.refreshToken,
      user: result.user,
      employeeId: result.user?.employeeId || registerEmployeeId.value,
    });
  } catch (error) {
    registerErrors.value = { employeeId: error?.message || '注册失败，请稍后重试。' };
    showToast(error?.message || '注册失败，请稍后重试。', 'error');
  } finally {
    submitting.value = false;
  }
};
</script>

<style scoped>
.login-shell {
  position: relative;
  display: flex;
  align-items: stretch;
  min-height: 100vh;
  font-family: var(--font-sans);
  -webkit-font-smoothing: antialiased;
  text-rendering: optimizeLegibility;
}

/* 大屏锁一屏高度，装饰层才能按视口铺满 */
@media (min-width: 1024px) {
  .login-shell { height: 100dvh; overflow: hidden; }
}

.login-deco {
  position: absolute;
  inset: 0;
  z-index: 0;
  display: none;
  background: linear-gradient(112deg, #EAF3FC 0%, #F3F7FD 52%, #F8FAFE 100%);
}
/* 一层细格，像台账纸：静态、不吃 GPU */
.login-deco::after {
  content: '';
  position: absolute;
  inset: 0;
  background-image:
    linear-gradient(to right, rgba(15, 30, 51, .055) 1px, transparent 1px),
    linear-gradient(to bottom, rgba(15, 30, 51, .055) 1px, transparent 1px);
  background-size: 44px 44px;
  -webkit-mask-image: linear-gradient(100deg, #000 0%, #000 26%, transparent 50%);
  mask-image: linear-gradient(100deg, #000 0%, #000 26%, transparent 50%);
}
@media (min-width: 1024px) {
  .login-deco { display: block; }
}

.login-hero {
  position: relative;
  display: none;
  flex-direction: column;
  justify-content: space-between;
  padding: 2.5rem 3rem;
}
@media (min-width: 1024px) {
  .login-hero { display: flex; width: 54%; }
}
@media (min-width: 1280px) {
  .login-hero { width: 55%; padding-left: 4rem; padding-right: 4rem; }
}

.login-hero-brand {
  position: relative;
  z-index: 10;
  display: flex;
  align-items: center;
  gap: .75rem;
}

.login-logo {
  display: grid;
  place-items: center;
  width: 2.25rem;
  height: 2.25rem;
  border-radius: var(--r-md);
  background: var(--app-accent-deep);
  color: #fff;
}
.login-logo-sm { width: 2rem; height: 2rem; }
.login-logo-icon { width: 18px; height: 18px; }
.login-logo-sm .login-logo-icon { width: 16px; height: 16px; }

.login-brand {
  font-size: var(--fs-16);
  font-weight: 600;
  line-height: 1.3;
  color: var(--app-heading);
}
.login-brand-sm { font-size: var(--fs-14); }
.login-hero-tagline {
  margin-top: 2px;
  font-size: var(--fs-12);
  color: var(--app-text-4);
}

.login-hero-body {
  position: relative;
  z-index: 10;
  max-width: 30rem;
}
.login-hero-title {
  font-size: var(--fs-32);
  font-weight: 600;
  line-height: 1.3;
  color: var(--app-heading);
}
@media (min-width: 1280px) {
  .login-hero-title { font-size: 2.25rem; }
}
.login-hero-lead {
  margin-top: 1rem;
  font-size: var(--fs-14);
  line-height: 1.75;
  color: var(--app-text-3);
}

.login-chain {
  margin-top: 2rem;
  border-top: 1px solid rgba(15, 30, 51, .14);
}
.login-chain-row {
  display: flex;
  gap: 1.25rem;
  padding: .8rem 0;
  border-bottom: 1px solid rgba(15, 30, 51, .1);
}
.login-chain-term {
  flex: 0 0 3rem;
  font-size: var(--fs-13);
  font-weight: 600;
  color: var(--app-accent-deep);
}
.login-chain-desc {
  margin: 0;
  font-size: var(--fs-13);
  line-height: 1.6;
  color: var(--app-text-3);
}

.login-hero-footer { position: relative; z-index: 10; }
.login-hero-note { font-size: var(--fs-12); color: var(--app-text-4); }

.login-main {
  position: relative;
  display: flex;
  width: 100%;
  align-items: center;
  justify-content: center;
  padding: 2.5rem 1.5rem;
}
@media (min-width: 640px) {
  .login-main { padding-left: 2.5rem; padding-right: 2.5rem; }
}
@media (min-width: 1024px) {
  .login-main { width: 46%; padding-left: 3rem; padding-right: 3rem; }
}
@media (min-width: 1280px) {
  .login-main { width: 45%; padding-left: 4rem; padding-right: 4rem; }
}
.login-card { width: 100%; max-width: 23.5rem; }

.login-mobile {
  display: flex;
  align-items: center;
  gap: .625rem;
  margin-bottom: 2rem;
}
@media (min-width: 1024px) {
  .login-mobile { display: none; }
}
.login-mobile-tagline {
  font-size: var(--fs-12);
  color: var(--app-text-4);
}

.login-switch { margin-bottom: 1.75rem; }
.login-session {
  display: flex;
  align-items: center;
  margin-top: .75rem;
}
.login-session-text {
  margin-left: .4rem;
  font-size: var(--fs-12);
  color: var(--app-text-4);
}

.login-intro { margin-bottom: 1.5rem; }
.login-intro-title {
  font-size: var(--fs-24);
  font-weight: 600;
  line-height: 1.35;
  color: var(--app-heading);
}
.login-intro-desc {
  margin-top: .4rem;
  font-size: var(--fs-13);
  line-height: 1.7;
  color: var(--app-text-4);
}

.login-form > * + * { margin-top: 14px; }
.login-form-register > * + * { margin-top: 12px; }

.login-label {
  display: block;
  font-size: var(--fs-12);
  font-weight: 500;
  color: var(--app-text-3);
}
.login-field-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.login-link {
  font-size: var(--fs-12);
  color: var(--app-accent-strong);
}
.login-link:hover { text-decoration: underline; color: #1F6FB5; }

.login-input {
  display: flex;
  align-items: center;
  gap: .6rem;
  height: 44px;
  padding: 0 .85rem;
  border: 1.5px solid #D3E4F3;
  border-radius: 11px;
  background: rgba(255, 255, 255, .78);
  transition: border-color .2s, background .2s, box-shadow .2s;
}
.login-input:focus-within {
  border-color: #83C9F4;
  background: #fff;
  box-shadow: 0 0 0 3.5px rgba(131, 201, 244, .3);
}
.login-input-error,
.login-input-error:focus-within {
  border-color: #F0B4CC;
  background: #FDF4F8;
}
.login-input-spaced { margin-top: .5rem; }
.login-input-icon {
  height: 15px; width: 15px;
  flex: none;
  color: #6FA9E0;
  transition: color .18s;
}
.login-input:focus-within .login-input-icon { color: #2E8BD6; }
.login-input-field {
  flex: 1;
  min-width: 0;
  height: 100%;
  padding: 0;
  border: none;
  outline: none;
  background: transparent;
  font-size: 12px;
  color: #0B1B33;
}
.login-input-field::placeholder { color: #8497AC; }
.login-input-toggle {
  flex: none;
  padding: 3px;
  border: 0;
  border-radius: 6px;
  background: transparent;
  color: #8296AC;
  transition: color .18s;
}
.login-input-toggle:hover { color: #2E8BD6; }
.login-input-toggle-icon { width: 15px; height: 15px; }

.login-error {
  margin-top: 5px;
  font-size: var(--fs-12);
  line-height: 1.5;
  color: var(--app-rose-fg);
}
.login-error-form {
  margin: 0 0 8px;
  padding: 8px 12px;
  border-radius: 8px;
  font-size: 12px;
  text-align: center;
  color: #B23B3B;
  background: rgba(226, 88, 88, .1);
  border: 1px solid rgba(226, 88, 88, .3);
}
.login-field-error {
  margin-top: 5px;
  font-size: var(--fs-12);
  color: var(--app-rose-fg);
}

.login-slider-state {
  font-size: var(--fs-12);
  color: var(--app-text-5);
}
.login-slider-state-verified { color: var(--app-emerald-fg); }

.login-slider-track {
  position: relative;
  margin-top: .5rem;
  height: 46px;
  border-radius: 12px;
  overflow: hidden;
  border: 1px solid rgba(160, 199, 231, .5);
  background: linear-gradient(180deg, #FFFFFF 0%, #F5FAFF 100%);
  user-select: none;
  touch-action: none;
  transition: border-color .25s, background .25s;
}
.login-slider-track:hover { border-color: rgba(125, 177, 220, .75); }
.login-slider-track-error {
  border-color: #F0B4CC;
  background: #FDF4F8;
}
.login-slider-track-verified {
  border-color: rgba(47, 191, 143, .5);
  background: rgba(233, 248, 242, .9);
}

.login-slider-progress {
  position: absolute;
  inset: 0 auto 0 0;
  background: var(--app-accent-soft);
  transition: background .3s, width .32s cubic-bezier(.22, .61, .36, 1);
}
.login-slider-track-dragging .login-slider-progress { transition: background .3s; }
.login-slider-track-verified .login-slider-progress {
  background: var(--app-emerald-solid);
}

.login-slider-hint {
  position: absolute;
  inset: 0;
  z-index: 1;
  display: grid;
  place-items: center start;
  padding-left: 58px;
  font-size: var(--fs-13);
  font-weight: 500;
  color: var(--app-text-3);
  pointer-events: none;
  transition: opacity .2s, color .2s;
}
.login-slider-track-dragging .login-slider-hint { opacity: 0; }
.login-slider-track-verified .login-slider-hint {
  color: #FFFFFF;
  padding-left: 0;
  place-items: center;
}

.login-slider-handle {
  position: absolute;
  top: 3px; left: 3px;
  z-index: 2;
  display: grid;
  place-items: center;
  width: 40px; height: 40px;
  border-radius: 12px;
  border: none;
  background: var(--app-accent-strong);
  color: #FFFFFF;
  box-shadow: inset 0 1px 0 rgba(255, 255, 255, .28);
  cursor: grab;
  transition: background .25s, color .2s, transform .32s cubic-bezier(.22, .61, .36, 1);
}
.login-slider-track-dragging .login-slider-handle { transition: background .25s, color .2s; }
.login-slider-handle:hover {
  background: var(--app-accent-focus);
}
.login-slider-handle:active {
  cursor: grabbing;
  background: var(--app-accent-deep);
}
.login-slider-handle-icon { width: 18px; height: 18px; }
.login-slider-handle-success {
  background: #FFFFFF;
  color: var(--app-emerald-solid);
  cursor: default;
}
.login-slider-handle-success:hover,
.login-slider-handle-success:active {
  background: #FFFFFF;
  color: var(--app-emerald-solid);
  cursor: default;
}

.login-tab-bar {
  display: inline-flex;
  padding: 3px;
  border: 1px solid #D6E7F7;
  border-radius: 11px;
  background: #EAF3FC;
}
.login-tab {
  position: relative;
  padding: 7px 24px;
  border: 0;
  border-radius: 9px;
  background: transparent;
  color: #4F627A;
  font-size: 12px;
  font-weight: 600;
  letter-spacing: .04em;
  cursor: pointer;
  transition: color .3s;
}
.login-tab:hover { color: #2E8BD6; }
.login-tab-active { color: var(--app-accent-deep); }
.login-tab-bg {
  position: absolute;
  inset: 0;
  z-index: -1;
  border-radius: 9px;
  background: #FFFFFF;
  border: 1px solid var(--app-accent-line);
  box-shadow: 0 2px 8px -4px rgba(15, 30, 51, .18);
  animation: tab-slide-in .28s cubic-bezier(.2, .9, .25, 1);
}
@keyframes tab-slide-in {
  from { opacity: 0; transform: scale(.9) translateY(3px); }
  to   { opacity: 1; transform: scale(1) translateY(0); }
}

.login-submit {
  position: relative;
  display: flex;
  width: 100%;
  align-items: center;
  justify-content: center;
  gap: .55rem;
  height: 46px;
  overflow: hidden;
  border: 0;
  border-radius: 11px;
  background: var(--app-accent);
  color: var(--app-on-accent-solid);
  font-size: var(--fs-14);
  font-weight: 600;
  transition: filter .18s;
}
.login-submit:hover { filter: brightness(1.06); }
/* 原来的右移悬停缺 .group 祖先，一直没生效，这里不加位移 */
.login-submit-icon {
  width: 15px; height: 15px;
  transition: transform .3s cubic-bezier(.4, 0, .2, 1);
}

.login-footer {
  margin-top: 1.75rem;
  padding-top: 1rem;
  border-top: 1px solid #DCE7F2;
}
.login-footer-meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: var(--fs-12);
  color: var(--app-text-5);
}
.login-footer-copyright { white-space: nowrap; }
.login-footer-links {
  display: flex;
  align-items: center;
  gap: .625rem;
  white-space: nowrap;
}
.login-footer-sep {
  width: 3px; height: 3px;
  border-radius: 9999px;
  background-color: #C9D8E6;
}
.login-footer-link { transition: color .18s ease; }
.login-footer-link:hover { color: #2E8BD6; }

.login-session-dot {
  width: 5px;
  height: 5px;
  border-radius: 9999px;
  background-color: var(--app-emerald-solid);
}

@keyframes fade-up {
  from { opacity: 0; transform: translateY(14px); }
  to   { opacity: 1; transform: translateY(0); }
}
.login-fade {
  opacity: 0;
  animation: fade-up .8s cubic-bezier(.19, 1, .22, 1) forwards;
  animation-delay: var(--d, 0s);
}

@media (prefers-reduced-motion: reduce) {
  *, *::before, *::after {
    animation-duration: .01ms !important;
    animation-iteration-count: 1 !important;
    transition-duration: .01ms !important;
  }
}
</style>