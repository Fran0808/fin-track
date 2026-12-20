// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import type { ComponentProps } from 'react';
import { afterEach, expect, it, vi } from 'vitest';
import { SettingsView } from '../src/components/views/SettingsView';
import { api } from '../src/services/api';
import type { EmailSyncResponse, GoogleAuthStatus } from '../src/types';

const connectedStatus: GoogleAuthStatus = {
  connected: true,
  email: 'finanzas@example.test',
  lastSuccessfulSyncAt: '2026-09-29T20:15:00Z',
  lastSyncFailed: false,
};

const syncResult: EmailSyncResponse = {
  status: 'SUCCESS',
  scannedCount: 5,
  processedInBatch: 2,
  savedCount: 2,
  transactions: [],
  message: 'Completed',
};

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
});

function renderSettings(overrides: Partial<ComponentProps<typeof SettingsView>> = {}) {
  const props: ComponentProps<typeof SettingsView> = {
    googleStatus: connectedStatus,
    statusUnavailable: false,
    syncing: false,
    onSync: vi.fn().mockResolvedValue(syncResult),
    onStatusRefresh: vi.fn().mockResolvedValue(undefined),
    onOpenPairing: vi.fn(),
    ...overrides,
  };
  render(<SettingsView {...props} />);
  return props;
}

it('shows the real Gmail state and opens mobile pairing', () => {
  const props = renderSettings();
  expect(screen.getByText('finanzas@example.test')).toBeTruthy();
  expect(screen.getByText('Conectado')).toBeTruthy();
  fireEvent.click(screen.getByRole('button', { name: 'Vincular teléfono' }));
  expect(props.onOpenPairing).toHaveBeenCalledOnce();
});

it('issues a temporary MCP token on request and displays its lifetime', async () => {
  const issueToken = vi.spyOn(api, 'issueMcpToken')
    .mockResolvedValue({ token: 'synthetic.mcp.token', expiresIn: 900 });
  renderSettings();
  expect(screen.queryByLabelText('Token MCP')).toBeNull();
  expect(issueToken).not.toHaveBeenCalled();
  fireEvent.click(screen.getByRole('button', { name: 'Generar token MCP' }));
  const input = await screen.findByLabelText<HTMLInputElement>('Token MCP');
  expect(input.value).toBe('synthetic.mcp.token');
  expect(input.readOnly).toBe(true);
  expect(screen.getByText('Caduca en 15 minutos.')).toBeTruthy();
});

it('reports how many new movements were saved after a manual sync', async () => {
  const props = renderSettings();
  fireEvent.click(screen.getByRole('button', { name: 'Sincronizar ahora' }));
  expect(await screen.findByText('Sincronización completa: 2 movimientos nuevos.')).toBeTruthy();
  expect(props.onSync).toHaveBeenCalledOnce();
});

it('explains when a non-PEN receipt was omitted without marking the sync as failed', async () => {
  renderSettings({ onSync: vi.fn().mockResolvedValue({ ...syncResult, savedCount: 0, unsupportedCurrencyCount: 1 }) });
  fireEvent.click(screen.getByRole('button', { name: 'Sincronizar ahora' }));
  expect(await screen.findByText(/Se omitió 1 comprobante porque FinTrack solo importa movimientos en soles/)).toBeTruthy();
  expect(screen.queryByRole('alert')).toBeNull();
});

it('disconnects Gmail only after confirmation and refreshes its status', async () => {
  vi.spyOn(window, 'confirm').mockReturnValue(true);
  const disconnect = vi.spyOn(api, 'disconnectGoogle').mockResolvedValue(undefined);
  const props = renderSettings();
  fireEvent.click(screen.getByRole('button', { name: 'Desvincular Gmail' }));
  expect(await screen.findByText('Gmail fue desvinculado.')).toBeTruthy();
  expect(disconnect).toHaveBeenCalledOnce();
  expect(props.onStatusRefresh).toHaveBeenCalledOnce();
});
