import { computed, ref, watch } from 'vue';

export const ADMIN_PAGE_SIZE = 10;

export function usePager(source, pageSize = ADMIN_PAGE_SIZE) {
  const page = ref(1);
  // pageSize 可以传函数，便于按可视高度动态计算每页条数
  const size = () => {
    const value = typeof pageSize === 'function' ? pageSize() : pageSize;
    return Math.max(1, Number(value) || ADMIN_PAGE_SIZE);
  };

  const getList = () => {
    const value = typeof source === 'function' ? source() : source;
    if (value && typeof value === 'object' && 'value' in value) return value.value || [];
    return value || [];
  };

  const total = computed(() => getList().length);

  const totalPages = computed(() => Math.max(1, Math.ceil(total.value / size())));

  const paged = computed(() => {
    const list = getList();
    const start = (page.value - 1) * size();
    return list.slice(start, start + size());
  });

  const resetPage = () => { page.value = 1; };

  watch(totalPages, (n) => {
    if (page.value > n) page.value = n;
  });

  return { page, total, totalPages, paged, resetPage };
}
