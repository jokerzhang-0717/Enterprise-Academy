<template>
  <aside :class="['admin-sidebar', { 'admin-sidebar--collapsed': collapsed }]">

    <div class="brand-header" :title="collapsed ? '云舒艺境 · ADMIN CONSOLE 管理端' : undefined" @click="$emit('select-view', 'admin-dashboard')">
      <div class="brand-logo">
        <School class="sidebar-icon sidebar-brand-icon" />
        <span class="brand-logo-shield"></span>
      </div>
      <div class="brand-text">
        <div class="brand-name">云舒艺境</div>
        <div class="brand-sub">ADMIN CONSOLE · 管理端</div>
      </div>
    </div>

    <nav class="nav-menu">
      <div class="nav-section-label">平台管理</div>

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
      <div
        class="admin-card"
        @click="$emit('select-view', 'admin-profile')"
      >
        <div class="admin-card-avatar">
          <img v-if="user?.avatarUrl" :src="user.avatarUrl" alt="" class="admin-card-img" />
          <User v-else class="sidebar-icon sidebar-user-icon" />
          <span class="admin-card-dot"></span>
        </div>
        <div class="admin-card-text">
          <div class="admin-card-name">{{ user?.name || '王智远' }}</div>
          <div class="admin-card-title">{{ user?.title || '超级管理员' }}</div>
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
  School,
  Odometer,
  UserFilled,
  Collection,
  Tickets,
  Promotion,
  Calendar,
  Medal,
  OfficeBuilding,
  Clock,
  Memo,
  Star,
  User
} from '@element-plus/icons-vue';
import { PanelLeftClose, PanelLeftOpen } from 'lucide-vue-next';

const props = defineProps({
  currentView:    { type: String, default: 'admin-dashboard' },
  collapsed:      { type: Boolean, default: false },
  user: {
    type: Object,
    default: () => ({
      name: '王智远',
      title: '超级管理员',
      department: '平台运营部'
    })
  }
});

defineEmits(['select-view', 'toggle-collapse']);

const navItems = [
  { id: 'admin-dashboard',      label: '管理总览',   icon: Odometer },
  { id: 'admin-students',       label: '学员管理',   icon: UserFilled },
  { id: 'admin-departments',    label: '部门管理',   icon: OfficeBuilding },
  { id: 'admin-courses',        label: '课程管理',   icon: Collection },
  { id: 'admin-exams',          label: '考试管理',   icon: Tickets },
  { id: 'admin-question-bank',  label: '题库管理',   icon: Memo },
  { id: 'admin-leave',          label: '请假审批',   icon: Calendar },
  { id: 'admin-checkin',        label: '签到记录',   icon: Clock },
  { id: 'admin-certificates',   label: '证书管理',   icon: Medal },
  { id: 'admin-announcements',  label: '公告管理',   icon: Promotion },
  { id: 'admin-evaluations',    label: '培训评价',   icon: Star },
  { id: 'admin-profile',        label: '个人信息',   icon: User }
];

function isItemActive(id) {

  if (id === 'admin-exams' && props.currentView === 'admin-exam-paper') return true;
  return props.currentView === id;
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

.admin-sidebar {
  width: 240px;
  height: 100vh;
  display: flex;
  flex-direction: column;
  flex-shrink: 0;
  background: linear-gradient(180deg, var(--app-nav-ink) 0%, var(--app-nav-2) 60%, var(--app-nav-3) 100%);
  color: var(--app-nav-text-hi);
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
  border-bottom: 1px solid var(--app-brand-a14);
  cursor: pointer;
  transition:
    background 0.15s,
    padding var(--rail-motion, 0.22s) var(--rail-ease, cubic-bezier(0.22, 1, 0.36, 1)),
    gap var(--rail-motion, 0.22s) var(--rail-ease, cubic-bezier(0.22, 1, 0.36, 1));
}

.brand-header:hover {
  background: rgba(255, 255, 255, 0.03);
}

.brand-logo {
  position: relative;
  width: 40px;
  height: 40px;
  display: flex;
  align-items: center;
  justify-content: center;
  background: linear-gradient(135deg, var(--app-brand) 0%, var(--app-brand-deep) 100%);
  color: var(--app-nav-ink);
  border-radius: 12px;
  box-shadow: 0 2px 8px var(--app-brand-glow);
  flex-shrink: 0;
  transition:
    width var(--rail-motion) var(--rail-ease),
    height var(--rail-motion) var(--rail-ease),
    border-radius var(--rail-motion) var(--rail-ease);
}

.brand-logo-shield {
  position: absolute;
  top: -2px;
  right: -2px;
  width: 12px;
  height: 12px;
  background: #2FBF8F;
  border: 2px solid var(--app-nav-ink);
  border-radius: 50%;
  transition:
    width var(--rail-motion) var(--rail-ease),
    height var(--rail-motion) var(--rail-ease);
}

.sidebar-icon {
  display: block;
  width: 16px;
  height: 16px;
  flex: 0 0 auto;
}

.sidebar-brand-icon {
  width: 22px;
  height: 22px;
  color: var(--app-nav-ink);
}

.sidebar-user-icon {
  width: 20px;
  height: 20px;
  color: var(--app-brand);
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
  color: #F4F7FB;
  letter-spacing: -0.025em;
  line-height: 1.375;
}

.brand-sub {
  font-size: 9px;
  font-weight: 600;
  color: var(--app-brand);
  letter-spacing: 0.12em;
  text-transform: uppercase;
  white-space: nowrap;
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

.nav-section-label {
  padding: 0 14px 8px;
  font-size: 10px;
  font-weight: 600;
  letter-spacing: 0.18em;
  color: var(--app-nav-muted);
  text-transform: uppercase;
  white-space: nowrap;
  overflow: hidden;
  max-width: 200px;
  transition:
    opacity 0.12s ease,
    max-width var(--rail-motion) var(--rail-ease),
    padding var(--rail-motion) var(--rail-ease);
}

.nav-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  width: 100%;
  padding: 10px 14px;
  font-size: 14px;
  font-weight: 500;
  color: var(--app-nav-text);
  background: transparent;
  border: none;
  border-left: 3px solid transparent;
  border-radius: 8px;
  transition:
    background 0.15s,
    color 0.15s,
    border-color 0.15s,
    border-left-width var(--rail-motion) var(--rail-ease),
    padding var(--rail-motion) var(--rail-ease);
  text-align: left;
}

.nav-item:hover {
  background: rgba(255, 255, 255, 0.06);
  color: var(--app-nav-text-hi);
}

.nav-item--active {
  background: var(--app-brand-a12);
  border-left-color: var(--app-brand);
  color: var(--app-nav-text-active);
  font-weight: 600;
}

.nav-item--active:hover {
  background: var(--app-brand-a14);
  color: var(--app-nav-text-active);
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

.sidebar-footer {
  margin-top: auto;
  padding: 12px;
  border-top: 1px solid rgba(255, 255, 255, 0.08);
  transition: padding var(--rail-motion) var(--rail-ease);
}

.admin-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px;
  background: rgba(255, 255, 255, 0.05);
  border: 1px solid rgba(255, 255, 255, 0.09);
  border-radius: 16px;
  transition:
    background 0.15s,
    padding var(--rail-motion) var(--rail-ease),
    gap var(--rail-motion) var(--rail-ease);
}

.admin-card:hover {
  background: rgba(255, 255, 255, 0.08);
}

.admin-card-avatar {
  position: relative;
  width: 36px;
  height: 36px;
  display: flex;
  align-items: center;
  justify-content: center;
  overflow: visible;
  border-radius: 50%;
  background: linear-gradient(135deg, var(--app-brand), var(--app-brand-deep));
  color: var(--app-nav-ink);
  flex-shrink: 0;
  transition:
    width var(--rail-motion) var(--rail-ease),
    height var(--rail-motion) var(--rail-ease);
}

.admin-card-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  border-radius: 50%;
}

.admin-card-dot {
  position: absolute;
  bottom: -1px;
  right: -1px;
  width: 10px;
  height: 10px;
  background: #2FBF8F;
  border: 2px solid var(--app-nav-2);
  border-radius: 50%;
}

.admin-card-text {
  flex: 1;
  min-width: 0;
  max-width: 160px;
  max-height: 44px;
  margin-left: 10px;
  overflow: hidden;
  transition:
    opacity 0.14s ease,
    max-width var(--rail-motion) var(--rail-ease),
    max-height var(--rail-motion) var(--rail-ease),
    margin var(--rail-motion) var(--rail-ease);
}

.admin-card-name {
  font-size: 14px;
  font-weight: 700;
  color: #F4F7FB;
  line-height: 1.25;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.admin-card-title {
  margin-top: 2px;
  font-size: 11px;
  color: var(--app-nav-text);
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
  color: var(--app-nav-text);
  background: transparent;
  border: none;
  border-radius: 8px;
  transition: color 0.15s, background 0.15s;
  flex-shrink: 0;
  margin-left: 4px;
}

.logout-btn:hover {
  color: #E85D75;
  background: rgba(255, 255, 255, 0.08);
}

/* 折叠开关占用原来退出按钮的位置（退出仍在顶栏头像菜单里） */
.sidebar-collapse-btn:hover {
  color: #F4F7FB;
  background: rgba(255, 255, 255, 0.08);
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

.sidebar-collapse-btn:focus-visible {
  outline: 2px solid var(--app-accent);
  outline-offset: 2px;
}

@media (prefers-reduced-motion: reduce) {
  .admin-sidebar,
  .admin-sidebar :deep(*) {
    transition: none !important;
  }
}

/* 折叠态：只留 76px 图标列。内外边距一路都是过渡值，点下去不会瞬移 */
.admin-sidebar--collapsed {
  width: 76px;
}

/* 不切 justify-content：靠 padding-left 从 20 收到 12，logo 始终停在离栏左 20px 的位置 */
.admin-sidebar--collapsed .brand-header {
  padding: 16px 8px 16px 12px;
  gap: 0;
}

/* 文字不做 display:none，跟着栏宽一起收窄淡出，避免点击瞬间「跳一下」 */
.admin-sidebar--collapsed .brand-text,
.admin-sidebar--collapsed .nav-label,
.admin-sidebar--collapsed .admin-card-text {
  opacity: 0;
  max-width: 0;
  pointer-events: none;
}

/* 竖排时这行字虽然看不见（opacity 0 / max-width 0）但仍占两行高度，会把折叠按钮顶下去，
   所以折叠态连高度一起收到 0，卡片里只剩头像 + 折叠按钮 */
.admin-sidebar--collapsed .admin-card-text {
  max-height: 0;
  margin-left: 0;
}

.admin-sidebar--collapsed .nav-section-label {
  opacity: 0;
  max-width: 0;
  padding: 0;
  pointer-events: none;
}

.admin-sidebar--collapsed .nav-menu {
  padding: 12px 8px;
}

/* 图标靠 padding-left 22（8 + 22 + 8 = 居中）而不是 justify-content:center，位置连续不跳 */
.admin-sidebar--collapsed .nav-item {
  padding: 11px 0 11px 22px;
  border-left-width: 0;
}

.admin-sidebar--collapsed .nav-item-left {
  gap: 0;
}

.admin-sidebar--collapsed .sidebar-footer {
  padding: 8px;
}

/* 折叠态顶部：40px 的 logo 放进 76px 栏里会顶满，收一档留呼吸 */
.admin-sidebar--collapsed .brand-logo {
  width: 36px;
  height: 36px;
  border-radius: 11px;
}

.admin-sidebar--collapsed .brand-logo-shield {
  top: -1px;
  right: -1px;
  width: 10px;
  height: 10px;
  border-width: 2px;
}

/* 折叠态底部：卡片竖排，头像与折叠按钮都居中，别被 flex 拉伸成椭圆 */
.admin-sidebar--collapsed .admin-card {
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 8px;
  padding: 8px 0;
}

.admin-sidebar--collapsed .admin-card-avatar {
  width: 32px;
  height: 32px;
}

.admin-sidebar--collapsed .admin-card-dot {
  width: 8px;
  height: 8px;
  bottom: 0;
  right: 0;
}

.admin-sidebar--collapsed .logout-btn {
  margin-left: 0;
}
</style>
