import { useEffect, useState } from 'react';
import { api } from '../../services/api';
import type { McpAccessToken } from '../../types';

export function McpAccessPanel() {
  const [access, setAccess] = useState<McpAccessToken | null>(null);
  const [issuing, setIssuing] = useState(false);
  const [message, setMessage] = useState('');

  useEffect(() => {
    if (!access) return;
    const timer = window.setTimeout(() => {
      setAccess(null);
      setMessage('El token caducó. Genera otro para continuar.');
    }, access.expiresIn * 1000);
    return () => window.clearTimeout(timer);
  }, [access]);

  const issueToken = async () => {
    setAccess(null);
    setMessage('');
    setIssuing(true);
    try {
      setAccess(await api.issueMcpToken());
    } catch {
      setMessage('No se pudo generar el token MCP. Inténtalo de nuevo.');
    } finally {
      setIssuing(false);
    }
  };

  const copyToken = async () => {
    if (!access) return;
    try {
      await navigator.clipboard.writeText(access.token);
      setMessage('Token copiado.');
    } catch {
      setMessage('No se pudo copiar el token. Selecciónalo y cópialo manualmente.');
    }
  };

  return (
    <section className="surface p-5 sm:p-6" aria-labelledby="mcp-access-title">
      <h2 id="mcp-access-title" className="font-display text-lg font-semibold text-ink">Acceso MCP</h2>
      <p className="mt-1 text-sm leading-6 text-muted">
        Genera un token temporal para que tu cliente MCP consulte tus resúmenes mensuales.
      </p>
      <button
        type="button"
        onClick={() => void issueToken()}
        disabled={issuing}
        className="mt-4 rounded-xl border border-line bg-white px-4 py-2.5 text-sm font-semibold text-brand hover:bg-canvas disabled:opacity-50"
      >
        {issuing ? 'Generando…' : 'Generar token MCP'}
      </button>
      {access && (
        <div className="mt-4 max-w-lg space-y-2">
          <label htmlFor="mcp-access-token" className="block text-sm font-semibold text-ink">Token MCP</label>
          <div className="flex flex-wrap gap-2">
            <input
              id="mcp-access-token"
              readOnly
              autoComplete="off"
              spellCheck={false}
              value={access.token}
              className="min-w-0 flex-1 rounded-xl border border-line px-3 py-2 font-mono text-sm"
            />
            <button
              type="button"
              onClick={() => void copyToken()}
              className="rounded-xl border border-line px-3 py-2 text-sm font-semibold text-brand hover:bg-canvas"
            >
              Copiar token
            </button>
          </div>
          <p className="text-xs text-muted">Caduca en {Math.round(access.expiresIn / 60)} minutos.</p>
        </div>
      )}
      {message && <p role="status" className="mt-3 text-sm text-ink">{message}</p>}
    </section>
  );
}
