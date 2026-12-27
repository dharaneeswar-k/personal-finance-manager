import { useQuery } from '@tanstack/react-query';
import { api, type Account, type Category } from './api';

export function useAccounts() {
  return useQuery({ queryKey: ['accounts'], queryFn: () => api<Account[]>('/accounts') });
}

export function useCategories() {
  return useQuery({ queryKey: ['categories'], queryFn: () => api<Category[]>('/categories') });
}

/** Accounts he can choose. An inactive one stays only if it is already chosen. */
export const usable = <T extends { id: number; active: boolean }>(items: T[] | undefined, keep?: number | null) =>
  (items ?? []).filter((i) => i.active || i.id === keep);
