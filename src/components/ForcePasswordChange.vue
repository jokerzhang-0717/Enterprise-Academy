<template>
  <div class="pw-backdrop" role="presentation">
    <section
      class="pw-panel"
      role="dialog"
      aria-modal="true"
      aria-labelledby="pw-title"
      aria-describedby="pw-desc"
    >
      <header class="pw-head">
        <span class="pw-badge">
          <KeyRound />
          安全设置
        </span>
        <h2 id="pw-title" class="pw-title">请先设置你自己的登录密码</h2>
        <p id="pw-desc" class="pw-desc">
          {{ userName ? `${userName}，` : '' }}你当前用的是管理员下发的一次性密码，只能用来完成这一次改密。
          设置新密码后即可进入平台，之后请用新密码登录。
        </p>
      </header>

      <form class="pw-form" @submit.prevent="submit">
        <label class="pw-field">
          <span class="pw-label">当前密码（管理员下发的那个）</span>
          <input
            v-model="oldPassword"
            ref="oldInput"
            class="pw-input"
            type="password"
            autocomplete="current-password"
            placeholder="请输入一次性密码"
          />
        </label>

        <label class="pw-field">
          <span class="pw-label">新密码</span>
          <input
            v-model="newPassword"
            class="pw-input"
            type="password"
            autocomplete="new-password"
            placeholder="至少 6 位，建议字母加数字"
          />
        </label>

        <label class="pw-field">
          <span class="pw-label">确认新密码</span>
          <input
            v-model="confirmPassword"
            class="pw-input"
            type="password"
            autocomplete="new-password"
            placeholder="再输入一次新密码"
          />
        </label>

        <p v-if="error" class="pw-error">{{ error }}</p>

        <button type="submit" class="pw-submit" :disabled="submitting">
          {{ submitting ? '正在保存…' : '设置新密码并进入平台' }}
        </button>
        <button type="button" class="pw-logout" :disabled="submitting" @click="emit('logout')">
          退出登录
        </button>
      </form>
    </section>
  </div>
</template>

<script setup>
import { nextTick, onMounted, ref } from 'vue';
import { KeyRound } from 'lucide-vue-next';
import { changePassword } from '../api/index.js';

const props = defineProps({
  userName: {
    type: String,
    default: '',
  },
});

const emit = defineEmits(['changed', 'logout']);

const oldPassword = ref('');
const newPassword = ref('');
const confirmPassword = ref('');
const error = ref('');
const submitting = ref(false);
const oldInput = ref(null);

onMounted(() => nextTick(() => oldInput.value?.focus()));

const submit = async () => {
  error.value = '';
  if (!oldPassword.value) {
    error.value = '请输入管理员下发的一次性密码。';
    return;
  }
  if (!newPassword.value || newPassword.value.length < 6) {
    error.value = '新密码至少需要 6 位。';
    return;
  }
  if (newPassword.value === oldPassword.value) {
    error.value = '新密码不能与一次性密码相同。';
    return;
  }
  if (newPassword.value !== confirmPassword.value) {
    error.value = '两次输入的新密码不一致。';
    return;
  }
  if (submitting.value) return;
  submitting.value = true;
  try {
    const session = await changePassword(oldPassword.value, newPassword.value);
    emit('changed', session);
  } catch (err) {
    error.value = err?.message || '密码修改失败，请稍后重试。';
  } finally {
    submitting.value = false;
  }
};
</script>

<style scoped>
.pw-backdrop {
  position: fixed;
  inset: 0;
  z-index: 240;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px;
  background: rgba(9, 13, 26, 0.66);
  backdrop-filter: blur(6px);
}

.pw-panel {
  width: min(460px, 100%);
  max-height: calc(100dvh - 48px);
  overflow-y: auto;
  padding: 26px 28px 22px;
  border-radius: 20px;
  border: 1px solid var(--app-border);
  background: var(--app-surface);
  box-shadow: 0 24px 60px rgba(8, 12, 24, 0.32);
  color: var(--app-text);
}

.pw-head {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.pw-badge {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  align-self: flex-start;
  padding: 4px 10px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 600;
  color: var(--app-accent-deep);
  background: var(--app-accent-soft);
  border: 1px solid var(--app-accent-border);
}

.pw-badge svg {
  width: 14px;
  height: 14px;
}

.pw-title {
  margin: 0;
  font-size: 19px;
  font-weight: 700;
  line-height: 1.35;
}

.pw-desc {
  margin: 0;
  font-size: 13px;
  line-height: 1.7;
  color: var(--app-text-3);
}

.pw-form {
  display: flex;
  flex-direction: column;
  gap: 14px;
  margin-top: 20px;
}

.pw-field {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.pw-label {
  font-size: 12px;
  font-weight: 600;
  color: var(--app-text-3);
}

.pw-input {
  height: 40px;
  padding: 0 12px;
  border-radius: 10px;
  border: 1px solid var(--app-border);
  background: var(--app-surface-2);
  color: var(--app-text);
  font-size: 14px;
  outline: none;
  transition: border-color 0.15s ease, box-shadow 0.15s ease;
}

.pw-input:focus {
  border-color: var(--app-accent);
  box-shadow: 0 0 0 3px var(--app-accent-soft);
}

.pw-error {
  margin: 0;
  padding: 8px 10px;
  border-radius: 10px;
  font-size: 12.5px;
  color: var(--app-red-600);
  background: var(--app-red-100);
}

.pw-submit {
  height: 42px;
  border: 0;
  border-radius: 11px;
  background: var(--app-accent-deep);
  color: #fff;
  font-size: 14px;
  font-weight: 600;
  cursor: pointer;
  transition: filter 0.15s ease;
}

.pw-submit:hover:not(:disabled) {
  filter: brightness(1.06);
}

.pw-submit:disabled {
  opacity: 0.6;
  cursor: default;
}

.pw-logout {
  height: 34px;
  border: 0;
  background: transparent;
  color: var(--app-text-5);
  font-size: 12.5px;
  cursor: pointer;
}

.pw-logout:hover {
  color: var(--app-text-3);
  text-decoration: underline;
}
</style>