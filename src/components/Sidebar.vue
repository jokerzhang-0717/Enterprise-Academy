<template>
  <aside :class="['sidebar', { 'sidebar--collapsed': collapsed }]">

    <div class="brand-header" :title="collapsed ? '云舒艺境 · ENTERPRISE ACADEMY' : undefined" @click="$emit('select-view', 'home')">
      <div class="brand-logo">
        <School class="sidebar-icon sidebar-brand-icon" />
      </div>
      <div class="brand-text">
        <div class="brand-name">云舒艺境</div>
        <div class="brand-sub">ENTERPRISE ACADEMY</div>
      </div>
    </div>

    <nav class="nav-menu">
      <button
        v-for="item in navItems"
        :key="item.id"
        :class="['nav-item', isItemActive(item.id) ? 'nav-item--active' : '']"
        :title="item.label"
        :aria-current="isItemActive(item.id) ? 'page' : undefined"
        @click="$emit('select-view', item.id)"
      >
        <div class="nav-item-left">
          <component :is="item.icon" class="sidebar-icon" />
          <span class="nav-label">{{ item.label }}</span>
        </div>
      </button>
    </nav>

    <div class="sidebar-footer">
      <div class="user-card">
        <div class="user-card-info">
          <div class="user-card-avatar">
            <img v-if="user?.avatarUrl" :src="user.avatarUrl" alt="" class="user-card-img" />
            <User v-else class="sidebar-icon sidebar-user-icon" />
          </div>
          <div class="user-card-text">
            <div class="user-card-name">{{ user?.name || '未命名用户' }}</div>
            <div class="user-card-title">{{ user?.title || '暂无职位信息' }}</div>
          </div>
        </div>
        <button
          class="logout-btn sidebar-collapse-btn"
          :aria-label="collapsed ? '展开侧边栏' : '收起侧边栏'"
          :aria-expanded="!collapsed"
          :title="collapsed ? '展开侧边栏' : '收起侧边栏，只保留图标'"
          @click.stop="$emit('toggle-collapse')"
        >
          <PanelLeftOpen v-if="collapsed" class="sidebar-icon sidebar-collapse-icon" />
          <PanelLeftClose v-else class="sidebar-icon sidebar-collapse-icon" />
        </button>
      </div>
    </div>

  </aside>
</template>

<script setup>
import {
  House,
  Reading,
  DocumentChecked,
  DataAnalysis,
  Calendar,
  Bell,
  Medal,
  User,
  School
} from '@element-plus/icons-vue';
import { PanelLeftClose, PanelLeftOpen } from 'lucide-vue-next';

const props = defineProps({
  currentView:         { type: String,  default: 'home' },
  collapsed:           { type: Boolean, default: false },
  user: {
    type: Object,
    default: () => ({
      name: '李明',
      title: '高级研发工程师',
      department: '研发部'
    })
  }
});

defineEmits(['select-view', 'toggle-collapse']);

const navItems = [
  { id: 'home',         label: '首页',           icon: House },
  { id: 'courses',      label: '课程学习中心',     icon: Reading },
  { id: 'exams',        label: '考试与测评中心',   icon: DocumentChecked },
  { id: 'analytics',    label: '个人学习看板',     icon: DataAnalysis },
  { id: 'attendance',   label: '培训考勤与请假',   icon: Calendar },
  { id: 'messages',     label: '消息中心',         icon: Bell },
  { id: 'certificates', label: '荣誉证书与问答',   icon: Medal },
  { id: 'profile',      label: '个人中心',         icon: User }
];

// 详情/答题/成绩等子页面对应的路由名不叫父级名字，这里补上，否则侧栏高亮会掉。
const SUB_VIEWS = {
  courses: ['course-player'],
  exams: ['exam-detail', 'exam-taking', 'exam-taking-by-id', 'exam-result', 'exam-result-details'],
  messages: ['messages-detail']
};

function isItemActive(id) {
  if (props.currentView === id) {
    return true;
  }
  const children = SUB_VIEWS[id];
  return Boolean(children && children.includes(props.currentView));
}
</script>

<style scoped>

* {
  margin: 0;
  padding: 0;
  box-sizing: border-box;
}

button {
  font-family: inherit;
  cursor: pointer;
}

.sidebar {
  width: 240px;
  height: 100vh;
  display: flex;
  flex-direction: column;
  flex-shrink: 0;
  background: var(--app-surface);
  border-right: 1px solid var(--app-border);
  user-select: none;
  z-index: 20;
  overflow: hidden;
  contain: layout paint;
  --rail-motion: 0.24s;
  --rail-ease: cubic-bezier(0.4, 0, 0.2, 1);
  transition: width var(--rail-motion) var(--rail-ease);
}

.brand-header {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 20px;
  border-bottom: 1px solid var(--app-surface-3);
  cursor: pointer;
  transition:
    opacity 0.15s,
    padding var(--rail-motion) var(--rail-ease),
    gap var(--rail-motion) var(--rail-ease);
}

.brand-header:hover {
  opacity: 0.9;
}

.brand-logo {
  width: 40px;
  height: 40px;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--app-accent);
  border-radius: 12px;
  box-shadow: 0 1px 2px rgba(0, 0, 0, 0.05);
  flex-shrink: 0;
  transition:
    width var(--rail-motion) var(--rail-ease),
    height var(--rail-motion) var(--rail-ease),
    border-radius var(--rail-motion) var(--rail-ease);
}

.sidebar-icon {
  display: block;
  width: 16px;
  height: 16px;
  flex: 0 0 auto;
}

.sidebar-brand-icon {
  width: 24px;
  height: 24px;
  color: var(--app-on-fill);
}

.sidebar-user-icon {
  width: 20px;
  height: 20px;
  color: var(--app-accent-deep);
}

.sidebar-logout-icon {
  width: 18px;
  height: 18px;
}

.brand-text {
  min-width: 0;
  max-width: 200px;
  overflow: hidden;
  white-space: nowrap;
  transition:
    opacity 0.14s ease,
    max-width var(--rail-motion) var(--rail-ease);
}

.brand-name {
  font-size: 16px;
  font-weight: 700;
  color: var(--app-text);
  letter-spacing: -0.025em;
  line-height: 1.375;
}

.brand-sub {
  font-size: 10px;
  font-weight: 600;
  color: var(--app-text-4);
  letter-spacing: 0.05em;
  text-transform: uppercase;
}

.nav-menu {
  flex: 1;
  padding: 16px 12px;
  overflow-y: auto;
  display: flex;
  flex-direction: column;
  gap: 4px;
  transition: padding var(--rail-motion) var(--rail-ease);
}

.nav-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  width: 100%;
  padding: 10px 14px;
  font-size: 14px;
  font-weight: 500;
  color: var(--app-text-3);
  background: transparent;
  border: none;
  border-radius: 8px;
  transition:
    background 0.15s,
    color 0.15s,
    padding var(--rail-motion) var(--rail-ease);
  text-align: left;
}

.nav-item:hover {
  background: var(--app-page-bg);
  color: var(--app-text);
}

.nav-item--active {
  background: var(--app-accent);
  color: var(--app-on-accent-solid);
  font-weight: 600;
}

.nav-item--active:hover {
  background: var(--app-accent);
  color: var(--app-on-accent-solid);
}

.nav-item-left {
  display: flex;
  align-items: center;
  gap: 12px;
  min-width: 0;
  transition: gap var(--rail-motion) var(--rail-ease);
}

.nav-label {
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  max-width: 160px;
  transition:
    opacity 0.14s ease,
    max-width var(--rail-motion) var(--rail-ease);
}

.nav-badge {
  display: flex;
  align-items: center;
  justify-content: center;
  min-width: 20px;
  height: 20px;
  padding: 0 6px;
  font-size: 11px;
  font-weight: 700;
  border-radius: 9999px;
  flex-shrink: 0;
}

.nav-badge--purple {
  background: var(--app-violet);
  color: var(--app-ink-solid);
}

.nav-badge--red {
  background: var(--app-red-600);
  color: var(--app-on-fill);
}

.sidebar-footer {
  margin-top: auto;
  padding: 12px;
  background: var(--app-blue-25b);
  border-top: 1px solid var(--app-border);
  transition: padding var(--rail-motion) var(--rail-ease);
}

.user-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px;
  background: var(--app-blue-85);
  border: 1px solid var(--app-blue-line-110);
  border-radius: 16px;
  box-shadow: 0 1px 2px rgba(0, 0, 0, 0.05);
  transition:
    background 0.15s,
    padding var(--rail-motion) var(--rail-ease),
    gap var(--rail-motion) var(--rail-ease);
}

.user-card:hover {
  background: var(--app-blue-90);
}

.user-card-info {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
  flex: 1;
}

.user-card-avatar {
  width: 36px;
  height: 36px;
  display: flex;
  align-items: center;
  justify-content: center;
  overflow: hidden;
  border-radius: 50%;
  background: var(--app-accent);
  color: var(--app-on-accent-solid);
  flex-shrink: 0;
  box-shadow: 0 1px 2px rgba(0, 0, 0, 0.05);
  transition:
    width var(--rail-motion) var(--rail-ease),
    height var(--rail-motion) var(--rail-ease);
}

.user-card-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.user-card-text {
  min-width: 0;
  max-width: 160px;
  max-height: 46px;
  overflow: hidden;
  transition:
    opacity 0.14s ease,
    max-width var(--rail-motion) var(--rail-ease),
    max-height var(--rail-motion) var(--rail-ease);
}

.user-card-name {
  font-size: 15px;
  font-weight: 700;
  color: var(--app-ink-850);
  line-height: 1.25;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.user-card-title {
  margin-top: 2px;
  font-size: 12px;
  color: var(--app-text-4);
  line-height: 1.25;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.logout-btn {
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 6px;
  color: var(--app-text-2);
  background: transparent;
  border: none;
  border-radius: 8px;
  transition: color 0.15s, background 0.15s;
  flex-shrink: 0;
  margin-left: 4px;
}

.logout-btn:hover {
  color: var(--app-red-600);
  background: var(--app-wash-hover);
}

/* 折叠开关就占用户卡片右侧原来放退出按钮的位置（退出仍在顶栏头像菜单里） */
.sidebar-collapse-btn:hover {
  color: var(--app-text);
  background: var(--app-wash-hover);
}

.sidebar-collapse-btn:focus-visible {
  outline: 2px solid var(--app-accent);
  outline-offset: 2px;
}

.sidebar-collapse-icon {
  width: 18px;
  height: 18px;
  stroke-width: 1.9;
  opacity: 0.82;
  transition: opacity 0.15s;
}

.sidebar-collapse-btn:hover .sidebar-collapse-icon,
.sidebar-collapse-btn:focus-visible .sidebar-collapse-icon {
  opacity: 1;
}

@media (prefers-reduced-motion: reduce) {
  .sidebar,
  .sidebar :deep(*) {
    transition: none !important;
  }
}

/* 折叠态：只留 76px 图标列。文字靠收窄淡出而不是 display:none，避免点击瞬间跳变 */
.sidebar--collapsed {
  width: 76px;
}

.sidebar--collapsed .brand-header {
  padding: 16px 8px 16px 12px;
  gap: 0;
}

/* 和管理端对齐：折叠后 logo 收到 36px，别把 76px 的栏顶满 */
.sidebar--collapsed .brand-logo {
  width: 36px;
  height: 36px;
  border-radius: 11px;
}

.sidebar--collapsed .brand-text,
.sidebar--collapsed .nav-label,
.sidebar--collapsed .user-card-text {
  opacity: 0;
  max-width: 0;
  pointer-events: none;
}

/* 竖排时这行字看不见但仍占高度，会把折叠按钮顶下去，折叠态连高度一起收到 0 */
.sidebar--collapsed .user-card-text {
  max-height: 0;
  margin-left: 0;
}

.sidebar--collapsed .nav-menu {
  padding: 12px 8px;
}

.sidebar--collapsed .nav-item {
  padding: 11px 0 11px 22px;
}

.sidebar--collapsed .nav-item-left {
  gap: 0;
}

.sidebar--collapsed .sidebar-footer {
  padding: 8px;
}

.sidebar--collapsed .user-card {
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 8px;
  padding: 8px 0;
}

.sidebar--collapsed .user-card-avatar {
  width: 32px;
  height: 32px;
}

.sidebar--collapsed .logout-btn {
  margin-left: 0;
}
</style>
