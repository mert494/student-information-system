import { useEffect, useId, useState } from 'react';
import { errorText, type Status } from '../api/sis';

export type Resource<T> = { kind: 'loading' } | { kind: 'ready'; data: T } | { kind: 'error'; error: unknown };
export function useResource<T>(load: (signal: AbortSignal) => Promise<T>): [Resource<T>, () => void] {
  const [attempt, setAttempt] = useState(0);
  const [state, setState] = useState<Resource<T>>({ kind: 'loading' });
  useEffect(() => {
    const controller = new AbortController(); let active = true;
    setState({ kind: 'loading' });
    void load(controller.signal).then(data => { if (active && !controller.signal.aborted) setState({ kind: 'ready', data }); })
      .catch(error => { if (active && !controller.signal.aborted) setState({ kind: 'error', error }); });
    return () => { active = false; controller.abort(); };
  }, [load, attempt]);
  return [state, () => setAttempt(value => value + 1)];
}
export function ResourceMessage({ state, retry }: { state: Resource<unknown>; retry: () => void }) {
  if (state.kind === 'loading') return <p role="status">Yükleniyor…</p>;
  if (state.kind === 'error') return <div role="alert"><p>{errorText(state.error)}</p><button onClick={retry}>Tekrar dene</button></div>;
  return null;
}
export function Input({ label, value, onChange, readOnly = false, inputMode }: { label: string; value: string; onChange: (value: string) => void; readOnly?: boolean; inputMode?: 'numeric' | 'decimal' | 'email' }) {
  const id = useId();
  return <div className="mvp-field"><label htmlFor={id}>{label}</label><input id={id} value={value} onChange={event => onChange(event.target.value)} readOnly={readOnly} inputMode={inputMode} required /></div>;
}
export function StatusInput({ value, onChange }: { value: Status; onChange: (value: Status) => void }) {
  const id = useId();
  return <div className="mvp-field"><label htmlFor={id}>Durum</label><select id={id} value={value} onChange={event => onChange(event.target.value as Status)}><option value="ACTIVE">Aktif</option><option value="INACTIVE">Pasif</option></select></div>;
}
export function Problem({ error }: { error: unknown }) { return error ? <p role="alert">{errorText(error)}</p> : null; }
