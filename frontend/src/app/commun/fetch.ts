import { InjectionToken } from '@angular/core';

/** fetch du navigateur, remplacé dans les tests. */
export const FETCH = new InjectionToken<typeof fetch>('fetch', {
  providedIn: 'root',
  factory: () => globalThis.fetch.bind(globalThis),
});
