<template>
  <div class="code-text" :class="{ 'code-text--inline': inlineMode }">
    <template v-for="(seg, index) in segments" :key="index">
      <pre v-if="seg.type === 'code'" class="code-block"><span class="code-block__lang">{{ seg.lang }}</span><code v-html="seg.html"></code></pre>
      <p v-else class="code-text__p" v-html="seg.html"></p>
    </template>
  </div>
</template>

<script setup>
import { computed } from 'vue';
import { splitCodeSegments } from '../utils/codeText';

const props = defineProps({
  text: { type: String, default: '' },
  inlineMode: { type: Boolean, default: false }
});

const segments = computed(() => splitCodeSegments(props.text));
</script>

<style scoped>
.code-text {
  display: flex;
  flex-direction: column;
  gap: 8px;
  min-width: 0;
}

.code-text__p {
  margin: 0;
  white-space: pre-wrap;
  word-break: break-word;
  line-height: 1.7;
}

.code-text--inline {
  display: inline;
}

.code-block {
  position: relative;
  margin: 0;
  padding: 12px 14px;
  border-radius: 10px;
  background: #0F1B2A;
  border: 1px solid rgba(255, 255, 255, 0.08);
  color: #DCE6F2;
  font-family: 'JetBrains Mono', ui-monospace, SFMono-Regular, Consolas, monospace;
  font-size: 12.5px;
  line-height: 1.65;
  tab-size: 2;
  /* 代码按语义换行（语句边界），不硬折断；万一还有超长行，横向滚动兜底 */
  white-space: pre;
  overflow-x: auto;
  overscroll-behavior-x: contain;
}

.code-block__lang {
  position: absolute;
  top: 6px;
  right: 10px;
  font-size: 10px;
  letter-spacing: 0.08em;
  text-transform: uppercase;
  color: rgba(220, 230, 242, 0.35);
  pointer-events: none;
}

.code-block code {
  font: inherit;
}

:deep(.tk-keyword) { color: #8AB4F8; }
:deep(.tk-string) { color: #7FD1AE; }
:deep(.tk-comment) { color: #7C8FA3; font-style: italic; }
:deep(.tk-number) { color: #F0B37E; }
:deep(.code-inline) {
  padding: 1px 5px;
  border-radius: 5px;
  background: rgba(15, 27, 42, 0.08);
  border: 1px solid rgba(15, 27, 42, 0.1);
  font-family: 'JetBrains Mono', ui-monospace, Consolas, monospace;
  font-size: 0.92em;
}
</style>