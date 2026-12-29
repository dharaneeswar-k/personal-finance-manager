import { useQuery } from '@tanstack/react-query';
import { api, ApiError, sendForFile } from './api';
import script from './money-backup.gs?raw';

export type BackupMade = { at: string; kind: 'SERVER' | 'HAND' | 'NIGHTLY'; offSite: boolean };
export type BackupView = { last: BackupMade | null; nightlySince: string | null; lastNightly: BackupMade | null; databaseEndsOn: string | null; entries: number };
export type Look = { madeAt: string; entries: number; lastDay: string | null; entriesNow: number };

export const useBackup = (often?: boolean) => useQuery({ queryKey: ['backup'], queryFn: () => api<BackupView>('/backup'), staleTime: 0, refetchInterval: often ? 5000 : false });

export const makeBackup = (password: string) => sendForFile('/backup/file', { password });

/** An iPhone has no downloads list in an installed app, so there its own share sheet comes first. */
export const canShare = (file: File) => window.matchMedia('(pointer: coarse)').matches && !!navigator.canShare?.({ files: [file] });

export async function share(file: File) {
  try {
    await navigator.share({ files: [file] });
    return true;
  } catch (e) {
    if (e instanceof DOMException && e.name === 'AbortError') return false; // he closed it
    throw new ApiError(0, 'SHARE', 'Your phone did not open the share sheet. Use "Download it instead".');
  }
}

export function download(file: File) {
  const url = URL.createObjectURL(file), link = document.createElement('a');
  link.href = url;
  link.download = file.name;
  link.click();
  setTimeout(() => URL.revokeObjectURL(url), 60_000);
}

export const bothOf = (file: File, password: string) => {
  const form = new FormData();
  form.append('file', file);
  form.append('password', password);
  return form;
};

/** His own copy of the nightly script, with his address and key already in it. */
export const nightlyScript = (address: string, key: string, awake: boolean) =>
  script.replace("const ADDRESS = '';", `const ADDRESS = '${address}';`).replace("const KEY = '';", `const KEY = '${key}';`).replace('const KEEP_AWAKE = false;', `const KEEP_AWAKE = ${awake};`);
