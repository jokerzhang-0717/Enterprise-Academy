<template>
  <div class="login-shell">

    <div class="login-deco">
      <div class="login-deco__gradient"></div>
      <div class="login-deco__dots"></div>
      <div class="login-deco__glow login-deco__glow--tl"></div>
      <div class="login-deco__glow login-deco__glow--br"></div>
      <div class="login-deco__core-glow"></div>
      <div class="login-deco__orbits">
        <div class="login-deco__orbit login-deco__orbit--outer"></div>
        <div class="login-deco__orbit login-deco__orbit--dashed"></div>
        <div class="login-deco__orbit login-deco__orbit--middle"></div>
        <div class="login-deco__orbit login-deco__orbit--inner"></div>
        <div class="login-deco__satellite login-deco__satellite--outer"><i></i></div>
        <div class="login-deco__satellite login-deco__satellite--middle"><i></i></div>
        <div class="login-deco__satellite login-deco__satellite--inner"><i></i></div>
        <div class="login-deco__core"></div>
      </div>
    </div>
    <div class="login-deco__gradient login-deco__gradient--backdrop"></div>

    <aside class="login-hero">

      <div class="login-fade login-hero__brand" style="--d:.05s">
        <div class="login-hero__brand-row">
          <div class="login-logo">
            <GraduationCap class="login-logo__icon" />
          </div>
          <div>
            <div class="login-hero__brand-line">
              <span class="login-brand">云舒艺境</span>
              <span class="login-badge">ENTERPRISE</span>
            </div>
            <div class="login-hero__tagline">
              Corporate L&amp;D Operating System
            </div>
          </div>
        </div>
      </div>

      <div class="login-hero__body">
        <div class="login-fade login-hero__chip" style="--d:.12s">
          <span class="login-hero__chip-dot"></span>
          <span class="login-hero__chip-text">
            Next-Gen Corporate L&amp;D
          </span>
        </div>

        <h1 class="login-fade login-hero__title" style="--d:.2s">
          让每个岗位<br />
          都有清晰的<br />
          <span class="login-hero__accent">成长坐标</span>
        </h1>

        <p class="login-fade login-hero__lead" style="--d:.3s">
          基于角色模型与能力矩阵的自适应学习链路，构建业务敏捷驱动的千人千面成长引擎 —— 让培训投入可度量、可沉淀、可复用。
        </p>

        <ul class="login-fade login-hero__features" style="--d:.4s">
          <li v-for="(f, i) in features" :key="f.title" class="login-feature">
            <span class="login-feature__idx">{{ f.idx }}</span>
            <div class="login-feature__body">
              <div class="login-feature__title">{{ f.title }}</div>
              <div class="login-feature__desc">{{ f.desc }}</div>
            </div>
            <component :is="f.icon" class="login-feature__icon" />
          </li>
        </ul>
      </div>

      <div class="login-fade login-hero__footer" style="--d:.62s">
        <div class="login-hero__stats">
          <div v-for="(s, i) in stats" :key="s.label" class="login-stat" :class="{ 'login-stat--divided': i > 0 }">
            <div class="login-stat__label">{{ s.label }}</div>
            <div class="login-stat__value">{{ s.value }}</div>
          </div>
        </div>
        <div class="login-hero__compliance">
          <ShieldCheck class="login-hero__compliance-icon" />
          <span class="login-hero__compliance-text">
            ISO 27001 · 金融级数据防护 · 通过等保三级
          </span>
        </div>
      </div>
    </aside>

    <main class="login-main">
      <div class="login-card">

        <div class="login-fade login-mobile" style="--d:.05s">
          <div class="login-logo login-logo--sm">
            <GraduationCap class="login-logo__icon" />
          </div>
          <div>
            <div class="login-brand login-brand--sm">云舒艺境</div>
            <div class="login-mobile__tagline">Enterprise L&amp;D Platform</div>
          </div>
        </div>

        <div class="login-fade login-switch" style="--d:.1s">
          <div class="login-tab-bar">
            <button
              v-for="tab in tabs" :key="tab.key"
              type="button" @click="activeTab = tab.key"
              class="login-tab"
              :class="{ 'login-tab--active': activeTab === tab.key }"
            >
              <span v-if="activeTab === tab.key" class="login-tab__bg"></span>
              {{ tab.label }}
            </button>
          </div>
          <div class="login-session">
            <span class="login-session__dot"></span>
            <span class="login-session__text">
              Secure Intranet · 内网安全通道已建立
            </span>
          </div>
        </div>

        <div class="login-fade login-intro" style="--d:.16s">
          <div class="login-intro__accent"></div>
          <h2 class="login-intro__title">
            {{ activeTab === 'login' ? '欢迎回到培训工作台' : '创建培训账号' }}
          </h2>
          <p class="login-intro__desc">
            {{ activeTab === 'login' ? '请输入企业工号与密码，继续你的学习进度。' : '填写以下信息，加入企业人才培养体系。' }}
          </p>
        </div>

        <form v-if="activeTab === 'login'" class="login-form" @submit.prevent="handleSubmit" novalidate>

          <div class="login-fade" style="--d:.22s">
            <label class="login-label">Employee ID · 企业工号</label>
            <div class="login-input" :class="loginErrors.employeeId ? 'login-input--error' : ''">
              <User class="login-input__icon" />
              <input
                v-model.trim="employeeId"
                @input="clearLoginError('employeeId')"
                type="text"
                name="employeeId"
                autocomplete="username"
                autocapitalize="off"
                spellcheck="false"
                placeholder="YS-2024098"
                class="login-input__field login-input__field--mono"
                :aria-invalid="Boolean(loginErrors.employeeId)"
                aria-describedby="login-err-employeeId"
              />
            </div>
            <p v-if="loginErrors.employeeId" id="login-err-employeeId" class="login-error">
              {{ loginErrors.employeeId }}
            </p>
          </div>

          <div class="login-fade" style="--d:.28s">
            <div class="login-field__head">
              <label class="login-label">Password · 登录密码</label>
              <a href="#forgot" class="login-link" @click.prevent="handleForgot">忘记密码？</a>
            </div>
            <div class="login-input login-input--spaced" :class="loginErrors.password ? 'login-input--error' : ''">
              <Lock class="login-input__icon" />
              <input
                :type="showPassword ? 'text' : 'password'"
                v-model="password"
                @input="clearLoginError('password')"
                name="password"
                autocomplete="current-password"
                placeholder="请输入登录密码"
                class="login-input__field"
                :aria-invalid="Boolean(loginErrors.password)"
                aria-describedby="login-err-password"
              />
              <button type="button" class="login-input__toggle" @click="showPassword = !showPassword" aria-label="切换密码可见性">
                <Eye v-if="showPassword" class="login-input__toggle-icon" />
                <EyeOff v-else class="login-input__toggle-icon" />
              </button>
            </div>
            <p v-if="loginErrors.password" id="login-err-password" class="login-error">
              {{ loginErrors.password }}
            </p>
          </div>

          <div class="login-fade" style="--d:.34s">
            <div class="login-field__head">
              <span class="login-label">Behaviour Check · 行为验证</span>
              <span class="login-slider__state" :class="{ 'login-slider__state--verified': sliderVerified }">
                {{ sliderVerified ? '✓ VERIFIED' : 'PENDING' }}
              </span>
            </div>

            <div
              ref="sliderRef"
              class="login-slider__track"
              :class="{
                'login-slider__track--verified': sliderVerified,
                'login-slider__track--dragging': dragging,
                'login-slider__track--error': loginErrors.slider && !sliderVerified
              }"
              @pointerdown="startDrag"
            >
              <div class="login-slider__progress" :style="{ width: sliderVerified ? '100%' : (sliderPosition ? `${sliderPosition + HANDLE_SIZE + SLIDER_INSET}px` : '0px') }"></div>

              <span class="login-slider__hint">
                {{ sliderVerified ? '验证通过，安全信标就绪' : '按住滑块，拖动到最右端' }}
              </span>

              <div
                class="login-slider__handle"
                :class="sliderVerified ? 'login-slider__handle--success' : ''"
                :style="{ transform: `translateX(${sliderPosition}px)` }"
              >
                <Check v-if="sliderVerified" class="login-slider__handle-icon" />
                <ChevronsRight v-else class="login-slider__handle-icon" />
              </div>
            </div>
            <p v-if="loginErrors.slider && !sliderVerified" class="login-error">
              {{ loginErrors.slider }}
            </p>
          </div>

          <div class="login-fade" style="--d:.4s">
            <p v-if="loginErrors.form" class="login-error login-error--form">{{ loginErrors.form }}</p>
            <button type="submit" class="login-submit">
              <span>立即登录并开启学习</span>
              <ArrowRight class="login-submit__icon" />
            </button>
          </div>
        </form>

        <form v-else class="login-form login-form--register" @submit.prevent="handleRegister" novalidate>
          <div v-for="f in registerFields" :key="f.key" class="login-fade" :style="{ '--d': `${0.22 + f.order * 0.05}s` }">
            <label class="login-label">{{ f.label }}</label>
            <div class="login-input login-input--spaced" :class="registerErrors[f.key] ? 'login-input--error' : ''">
              <component :is="f.icon" class="login-input__icon" />
              <input
                v-model.trim="f.model.value" @input="clearRegisterError(f.key)"
                :type="f.type === 'password' ? (registerPasswordVisible[f.key] ? 'text' : 'password') : f.type"
                :placeholder="f.placeholder" :autocomplete="f.autocomplete"
                :aria-invalid="Boolean(registerErrors[f.key])" :aria-describedby="`reg-err-${f.key}`"
                class="login-input__field" :class="f.key === 'employeeId' ? 'login-input__field--mono' : ''"
              />
              <button
                v-if="f.type === 'password'"
                type="button"
                class="login-input__toggle"
                :aria-label="registerPasswordVisible[f.key] ? '隐藏密码' : '显示密码'"
                @click="toggleRegisterPassword(f.key)"
              >
                <Eye v-if="registerPasswordVisible[f.key]" class="login-input__toggle-icon" />
                <EyeOff v-else class="login-input__toggle-icon" />
              </button>
            </div>
            <p v-if="registerErrors[f.key]" :id="`reg-err-${f.key}`" class="login-field__error">
              {{ registerErrors[f.key] }}
            </p>
          </div>

          <div class="login-fade" style="--d:.5s">
            <button type="submit" class="login-submit">
              <span>注册并进入学习</span>
              <ArrowRight class="login-submit__icon" />
            </button>
          </div>
        </form>

        <div class="login-fade login-footer" style="--d:.56s">
          <div class="login-footer__meta">
            <span class="login-footer__copyright">© 2026 云舒艺境 LMS</span>
            <span class="login-footer__links">
              <a href="#privacy" class="login-footer__link" @click.prevent>隐私策略</a>
              <span class="login-footer__sep"></span>
              <a href="#iso" class="login-footer__link" @click.prevent>ISO 27001</a>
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
  GraduationCap, Cpu, FileCheck2, Play, ShieldCheck,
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

const features = [
  { idx: '01', title: '微服务架构', desc: '高并发弹性吞吐 · 秒级扩容', icon: Cpu },
  { idx: '02', title: '智能考试测评', desc: '自适应抽题引擎 · 多维防作弊', icon: FileCheck2 },
  { idx: '03', title: '断点续学联动', desc: '跨端进度漫游 · 无缝接续', icon: Play },
  { idx: '04', title: '合规认证闭环', desc: '证书链上防伪 · 自动核销', icon: ShieldCheck }
];

const stats = [
  { label: 'Uptime SLA', value: '99.99%' },
  { label: 'Certification', value: 'ISO 27001' },
  { label: 'Defence', value: '金融级' }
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
  { key: 'employeeId', order: 1, label: 'Employee ID · 企业工号', type: 'text', placeholder: '请输入企业工号', autocomplete: 'off', icon: Gauge, model: registerEmployeeId },
  { key: 'password', order: 2, label: 'Password · 设置密码', type: 'password', placeholder: '至少 6 位', autocomplete: 'new-password', icon: KeyRound, model: registerPassword },
  { key: 'confirmPassword', order: 3, label: 'Confirm · 确认密码', type: 'password', placeholder: '请再次输入密码', autocomplete: 'new-password', icon: ShieldCheck, model: confirmPassword }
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
  font-family: 'Sora', 'Noto Sans SC', ui-sans-serif, system-ui, sans-serif;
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
}
@media (min-width: 1024px) {
  .login-deco { display: block; }
}

.login-deco__gradient {
  position: absolute;
  inset: 0;
  background:
    radial-gradient(58% 52% at 18% 28%, rgba(131, 201, 244, .4) 0%, transparent 66%),
    radial-gradient(54% 50% at 88% 90%, rgba(147, 129, 255, .32) 0%, transparent 66%),
    radial-gradient(46% 44% at 60% 10%, rgba(163, 213, 255, .34) 0%, transparent 70%),
    linear-gradient(112deg, #E4F1FD 0%, #E9F2FC 34%, #EBEEFB 62%, #EDEAFB 100%);
}

/* 小屏不铺整套装饰，只留这层底色 */
.login-deco__gradient--backdrop { z-index: 0; }
@media (min-width: 1024px) {
  .login-deco__gradient--backdrop { display: none; }
}

.login-deco__dots {
  position: absolute;
  inset: 0;
  background-image: radial-gradient(rgba(46, 139, 214, .14) 1px, transparent 1px);
  background-size: 24px 24px;
  mask-image: radial-gradient(46% 58% at 16% 42%, #000 18%, transparent 88%);
  -webkit-mask-image: radial-gradient(46% 58% at 16% 42%, #000 18%, transparent 88%);
}

.login-deco__glow {
  position: absolute;
  border-radius: 50%;
  filter: blur(88px);
  will-change: transform;
}
.login-deco__glow--tl {
  top: -110px; left: -90px; width: 420px; height: 420px;
  background: rgba(83, 156, 232, .3);
  animation: glow-drift 19s ease-in-out infinite alternate;
}
.login-deco__glow--br {
  bottom: -130px; left: 30%; width: 400px; height: 400px;
  background: rgba(147, 129, 255, .22);
  animation: glow-drift 23s ease-in-out infinite alternate-reverse;
}
@keyframes glow-drift {
  from { transform: translate3d(0, 0, 0) scale(1); }
  to   { transform: translate3d(30px, -24px, 0) scale(1.07); }
}

.login-deco__core-glow {
  position: absolute;
  left: 44%; top: 50%;
  width: 36vw; height: 36vw;
  transform: translate(-50%, -50%);
  border-radius: 50%;
  background: radial-gradient(circle, rgba(163, 213, 255, .5) 0%, rgba(131, 201, 244, .2) 42%, transparent 70%);
}
.login-deco__orbits {
  position: absolute;
  left: 44%; top: 50%;
  width: 36vw; height: 36vw;
  transform: translate(-50%, -50%);
}
.login-deco__orbit { position: absolute; border-radius: 50%; }
.login-deco__orbit--outer  { inset: 0;   border: 1px solid rgba(131, 201, 244, .5); }
.login-deco__orbit--dashed { inset: 11%; border: 1px dashed rgba(147, 129, 255, .55); }
.login-deco__orbit--middle { inset: 23%; border: 1px solid rgba(131, 201, 244, .45); }
.login-deco__orbit--inner  { inset: 35%; border: 1px solid rgba(131, 201, 244, .6); }

.login-deco__satellite {
  position: absolute;
  border-radius: 50%;
  animation: satellite-spin linear infinite;
}
.login-deco__satellite i {
  position: absolute;
  top: -4px; left: 50%;
  margin-left: -4px;
  width: 8px; height: 8px;
  border-radius: 50%;
}
.login-deco__satellite--outer  { inset: 0;   animation-duration: 28s; }
.login-deco__satellite--outer i  { background: #83C9F4; box-shadow: 0 0 16px rgba(131, 201, 244, 1); }
.login-deco__satellite--middle { inset: 11%; animation-duration: 19s; animation-direction: reverse; }
.login-deco__satellite--middle i { background: #9381FF; box-shadow: 0 0 18px rgba(147, 129, 255, 1); }
.login-deco__satellite--inner  { inset: 23%; animation-duration: 36s; }
.login-deco__satellite--inner i  { background: #A3D5FF; box-shadow: 0 0 14px rgba(163, 213, 255, 1); }

.login-deco__core {
  position: absolute;
  inset: 42%;
  border-radius: 50%;
  background: radial-gradient(circle, rgba(163, 213, 255, .65) 0%, rgba(131, 201, 244, .18) 46%, transparent 72%);
}
@keyframes satellite-spin { to { transform: rotate(360deg); } }

.login-hero {
  position: relative;
  display: none;
  flex-direction: column;
  justify-content: space-between;
  overflow: hidden;
  padding: 2.75rem 3rem;
}
@media (min-width: 1024px) {
  .login-hero { display: flex; width: 54%; }
}
@media (min-width: 1280px) {
  .login-hero { width: 55%; padding-left: 4rem; padding-right: 4rem; }
}

.login-hero__brand { position: relative; z-index: 10; }
.login-hero__brand-row { display: flex; align-items: center; gap: .75rem; }
.login-hero__brand-line { display: flex; align-items: center; gap: .5rem; }

.login-logo {
  display: grid;
  place-items: center;
  width: 2.5rem; height: 2.5rem;
  border-radius: 13px;
  background: linear-gradient(138deg, #A3D5FF 0%, #83C9F4 42%, #9381FF 100%);
  color: #fff;
  box-shadow: 0 10px 22px -12px rgba(131, 201, 244, .9);
}
.login-logo--sm { width: 2.25rem; height: 2.25rem; border-radius: 11px; }
.login-logo__icon { width: 19px; height: 19px; }
.login-logo--sm .login-logo__icon { width: 17px; height: 17px; }

.login-brand {
  font-family: 'Sora', 'Noto Sans SC', sans-serif;
  font-weight: 700;
  letter-spacing: .06em;
  font-size: 17px;
  color: #0B1B33;
}
.login-brand--sm { font-size: 15px; }
.login-badge {
  border-radius: 999px;
  padding: 2px 7px;
  background: rgba(147, 129, 255, .2);
  border: 1px solid rgba(147, 129, 255, .38);
  color: #6B55E0;
  font-family: 'JetBrains Mono', monospace;
  font-size: 7.5px;
  letter-spacing: .22em;
}

.login-hero__tagline {
  margin-top: 3px;
  font-size: 8.5px;
  text-transform: uppercase;
  letter-spacing: .28em;
  color: #5B6B80;
}

.login-hero__body { position: relative; z-index: 10; }

.login-hero__chip {
  display: inline-flex;
  align-items: center;
  gap: .5rem;
  padding: 0 .75rem;
  border: 1px solid rgba(131, 201, 244, .6);
  border-radius: 999px;
  background-color: rgba(255, 255, 255, .55);
  backdrop-filter: blur(4px);
  -webkit-backdrop-filter: blur(4px);
}
.login-hero__chip-text {
  font-size: 9px;
  text-transform: uppercase;
  letter-spacing: .22em;
  color: #2E7AC0;
}

.login-hero__title {
  margin-top: 1.25rem;
  font-family: 'Sora', 'Noto Sans SC', sans-serif;
  font-weight: 800;
  /* 原模板的字号类在 index.css 里没定义，保持浏览器默认 h1 字号 */
  line-height: 1.16;
  color: #0B1B33;
}
.login-hero__accent {
  background: linear-gradient(96deg, #A3D5FF 0%, #83C9F4 34%, #9381FF 92%);
  -webkit-background-clip: text;
  background-clip: text;
  color: transparent;
}

.login-hero__lead {
  margin-top: 1.25rem;
  max-width: 25rem;
  font-size: 12.5px;
  line-height: 1.85;
  color: #41526A;
}

.login-hero__features {
  margin-top: 2rem;
  max-width: 26rem;
  border-top: 1px solid rgba(131, 201, 244, .35);
}
.login-feature {
  display: flex;
  align-items: center;
  gap: .95rem;
  padding: .82rem 0;
  border-bottom: 1px solid rgba(46, 139, 214, .18);
  transition: padding-left .3s ease;
}
.login-feature:hover { padding-left: .35rem; }
.login-feature__idx {
  width: 1.75rem;
  flex-shrink: 0;
  font-size: 10px;
  letter-spacing: .16em;
  color: #2E8BD6;
}
.login-feature__body { min-width: 0; flex: 1 1 0%; }
.login-feature__title {
  font-size: 12.5px;
  font-weight: 600;
  letter-spacing: .02em;
  color: #16233A;
}
.login-feature__desc {
  margin-top: 2px;
  font-size: 10.5px;
  color: #5B6B80;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.login-feature__icon {
  width: 15px; height: 15px;
  flex-shrink: 0;
  color: #6FA9E0;
  transition: color .3s cubic-bezier(.4, 0, .2, 1);
}
.login-feature:hover .login-feature__icon { color: #9381FF; }

.login-hero__footer { position: relative; z-index: 10; }
.login-hero__stats {
  display: flex;
  align-items: stretch;
  gap: 1.5rem;
  padding-top: 1.15rem;
  border-top: 1px solid rgba(46, 139, 214, .22);
}
.login-stat { flex: 1 1 0%; }
.login-stat--divided {
  border-left: 1px solid rgba(131, 201, 244, .35);
  padding-left: 1.5rem;
}
.login-stat__label {
  font-size: 8px;
  text-transform: uppercase;
  letter-spacing: .26em;
  color: #5B6B80;
}
.login-stat__value {
  margin-top: .25rem;
  font-family: 'Sora', 'Noto Sans SC', sans-serif;
  letter-spacing: -.01em;
  font-variant-numeric: tabular-nums;
  font-size: 19px;
  font-weight: 600;
  line-height: 1;
  color: #0B1B33;
}
.login-hero__compliance {
  display: flex;
  align-items: center;
  gap: .5rem;
  margin-top: .875rem;
}
.login-hero__compliance-icon {
  width: .75rem; height: .75rem;
  color: #2E8BD6;
}
.login-hero__compliance-text {
  font-size: 8.5px;
  text-transform: uppercase;
  letter-spacing: .22em;
  color: #5B6B80;
}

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
.login-mobile__tagline {
  font-size: 8px;
  text-transform: uppercase;
  letter-spacing: .22em;
  color: #5B6B80;
}

.login-switch { margin-bottom: 1.75rem; }
.login-session {
  display: flex;
  align-items: center;
  margin-top: .75rem;
}
.login-session__text {
  font-size: 8.5px;
  text-transform: uppercase;
  letter-spacing: .22em;
  color: #5B6B80;
}

.login-intro { margin-bottom: 1.5rem; }
.login-intro__accent {
  width: 34px; height: 3px;
  margin-bottom: .75rem;
  border-radius: 999px;
  background: linear-gradient(90deg, #83C9F4 0%, #9381FF 100%);
}
.login-intro__title {
  font-family: 'Sora', 'Noto Sans SC', sans-serif;
  font-weight: 800;
  font-size: 23px;
  line-height: 1.3;
  color: #0B1B33;
}
.login-intro__desc {
  margin-top: 6px;
  font-size: 11.5px;
  line-height: 1.625;
  color: #4F627A;
}

.login-form > * + * { margin-top: 14px; }
.login-form--register > * + * { margin-top: 12px; }

.login-label {
  display: block;
  font-family: 'JetBrains Mono', monospace;
  font-size: 8.5px;
  font-weight: 500;
  letter-spacing: .22em;
  text-transform: uppercase;
  color: #2E8BD6;
}
.login-field__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.login-link {
  font-family: 'JetBrains Mono', monospace;
  font-size: 8.5px;
  letter-spacing: .16em;
  color: #2E8BD6;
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
.login-input--error,
.login-input--error:focus-within {
  border-color: #F0B4CC;
  background: #FDF4F8;
}
.login-input--spaced { margin-top: .5rem; }
.login-input__icon {
  height: 15px; width: 15px;
  flex: none;
  color: #6FA9E0;
  transition: color .18s;
}
.login-input:focus-within .login-input__icon { color: #2E8BD6; }
.login-input__field {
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
.login-input__field::placeholder { color: #8497AC; }
.login-input__toggle {
  flex: none;
  padding: 3px;
  border: 0;
  border-radius: 6px;
  background: transparent;
  color: #8296AC;
  transition: color .18s;
}
.login-input__toggle:hover { color: #2E8BD6; }
.login-input__toggle-icon { width: 15px; height: 15px; }

.login-error {
  margin-top: 5px;
  font-size: 10px;
  line-height: 1.5;
  color: #C2417C;
}
.login-error--form {
  margin: 0 0 8px;
  padding: 8px 12px;
  border-radius: 8px;
  font-size: 12px;
  text-align: center;
  color: #B23B3B;
  background: rgba(226, 88, 88, .1);
  border: 1px solid rgba(226, 88, 88, .3);
}
.login-field__error {
  margin-top: 5px;
  font-size: 10px;
  color: #C2417C;
}

.login-slider__state {
  font-size: 8.5px;
  letter-spacing: .18em;
  color: #7C8FA3;
}
.login-slider__state--verified { color: #12866A; }

.login-slider__track {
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
.login-slider__track:hover { border-color: rgba(125, 177, 220, .75); }
.login-slider__track--error {
  border-color: #F0B4CC;
  background: #FDF4F8;
}
.login-slider__track--verified {
  border-color: rgba(47, 191, 143, .5);
  background: rgba(233, 248, 242, .9);
}

.login-slider__progress {
  position: absolute;
  inset: 0 auto 0 0;
  background: linear-gradient(90deg, #D8ECFF 0%, #BCE0FF 100%);
  transition: background .3s, width .32s cubic-bezier(.22, .61, .36, 1);
}
.login-slider__track--dragging .login-slider__progress { transition: background .3s; }
.login-slider__track--verified .login-slider__progress {
  background: linear-gradient(90deg, #2FBF8F 0%, #7BD9B8 100%);
}

.login-slider__hint {
  position: absolute;
  inset: 0;
  z-index: 1;
  display: grid;
  place-items: center start;
  padding-left: 58px;
  font-size: 11.5px;
  font-weight: 500;
  letter-spacing: .04em;
  color: #4E6B85;
  pointer-events: none;
  transition: opacity .2s, color .2s;
}
.login-slider__track--dragging .login-slider__hint { opacity: 0; }
.login-slider__track--verified .login-slider__hint {
  color: #FFFFFF;
  padding-left: 0;
  place-items: center;
}

.login-slider__handle {
  position: absolute;
  top: 3px; left: 3px;
  z-index: 2;
  display: grid;
  place-items: center;
  width: 40px; height: 40px;
  border-radius: 12px;
  border: none;
  background: linear-gradient(180deg, #74B6E9 0%, #418FCF 100%);
  color: #FFFFFF;
  box-shadow: inset 0 1px 0 rgba(255, 255, 255, .28);
  cursor: grab;
  transition: background .25s, color .2s, transform .32s cubic-bezier(.22, .61, .36, 1);
}
.login-slider__track--dragging .login-slider__handle { transition: background .25s, color .2s; }
.login-slider__handle:hover {
  background: linear-gradient(180deg, #67ADE3 0%, #3985C5 100%);
}
.login-slider__handle:active {
  cursor: grabbing;
  background: linear-gradient(180deg, #5EA3DA 0%, #337CBB 100%);
}
.login-slider__handle-icon { width: 18px; height: 18px; }
.login-slider__handle--success {
  background: #FFFFFF;
  color: #2FBF8F;
  cursor: default;
}
.login-slider__handle--success:hover,
.login-slider__handle--success:active {
  background: #FFFFFF;
  color: #2FBF8F;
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
.login-tab--active { color: #9381FF; }
.login-tab__bg {
  position: absolute;
  inset: 0;
  z-index: -1;
  border-radius: 9px;
  background: #FFFFFF;
  border: 1px solid rgba(147, 129, 255, .35);
  box-shadow: 0 4px 12px -6px rgba(147, 129, 255, .55);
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
  background: linear-gradient(108deg, #83C9F4 0%, #7BA9F3 46%, #9381FF 100%);
  color: #fff;
  font-family: 'Sora', 'Noto Sans SC', sans-serif;
  font-size: 12.5px;
  font-weight: 700;
  letter-spacing: .08em;
  box-shadow: 0 14px 28px -16px rgba(110, 110, 225, 1);
  transition: transform .22s, box-shadow .22s, filter .22s;
}
.login-submit:hover {
  transform: translateY(-1px);
  filter: brightness(1.05);
  box-shadow: 0 18px 32px -16px rgba(122, 108, 235, .9);
}
.login-submit:active { transform: translateY(0); }
/* 原来的右移悬停缺 .group 祖先，一直没生效，这里不加位移 */
.login-submit__icon {
  width: 15px; height: 15px;
  transition: transform .3s cubic-bezier(.4, 0, .2, 1);
}

.login-footer {
  margin-top: 1.75rem;
  padding-top: 1rem;
  border-top: 1px solid #DCE7F2;
}
.login-footer__meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 8.5px;
  letter-spacing: .16em;
  color: #7C8FA3;
}
.login-footer__copyright { white-space: nowrap; }
.login-footer__links {
  display: flex;
  align-items: center;
  gap: .625rem;
  white-space: nowrap;
}
.login-footer__sep {
  width: 3px; height: 3px;
  border-radius: 9999px;
  background-color: #C9D8E6;
}
.login-footer__link { transition: color .18s ease; }
.login-footer__link:hover { color: #2E8BD6; }

/* 等宽小字全场统一，字号/字距/颜色各自定义 */
.login-hero__tagline,
.login-hero__chip-text,
.login-feature__idx,
.login-stat__label,
.login-hero__compliance-text,
.login-mobile__tagline,
.login-session__text,
.login-slider__state,
.login-footer__meta,
.login-input__field--mono {
  font-family: 'JetBrains Mono', ui-monospace, SFMono-Regular, monospace;
  font-weight: 500;
}

.login-hero__chip-dot,
.login-session__dot {
  width: 5px; height: 5px;
  border-radius: 9999px;
  animation: pulse-heartbeat 2.1s ease-in-out infinite;
}
.login-hero__chip-dot { background-color: #2E8BD6; }
.login-session__dot { background-color: #2FBF8F; }
@keyframes pulse-heartbeat {
  0%, 100% { opacity: 1; transform: scale(1); }
  50%      { opacity: .3; transform: scale(.72); }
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