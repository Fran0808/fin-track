import { useState, type PointerEvent, type KeyboardEvent } from 'react';
import type { DailyExpense } from '../../types';
import { formatCurrency } from '../../utils';

export interface WeeklyExpense {
  weekNumber: number;
  startDay: number;
  endDay: number;
  activeEndDay: number;
  label: string;
  dateRangeLabel: string;
  amount: number;
  percentage: number;
}

const MONTH_INDEX: Record<string, number> = {
  enero: 0,
  febrero: 1,
  marzo: 2,
  abril: 3,
  mayo: 4,
  junio: 5,
  julio: 6,
  agosto: 7,
  septiembre: 8,
  setiembre: 8,
  octubre: 9,
  noviembre: 10,
  diciembre: 11,
};

const WEEKDAYS = [
  'Lunes',
  'Martes',
  'Miércoles',
  'Jueves',
  'Viernes',
  'Sábado',
  'Domingo',
] as const;

function resolveYearAndMonthIndex(monthLabel: string, explicitYear?: number, explicitMonth?: number): { year: number; monthIdx: number } {
  if (explicitYear != null && explicitMonth != null) {
    return { year: explicitYear, monthIdx: explicitMonth - 1 };
  }
  const normalized = monthLabel.toLowerCase().trim();
  const yearMatch = normalized.match(/\b(20\d{2})\b/);
  const year = yearMatch ? Number(yearMatch[1]) : new Date().getFullYear();
  for (const [name, monthIdx] of Object.entries(MONTH_INDEX)) {
    if (normalized.includes(name)) {
      return { year, monthIdx };
    }
  }
  return { year, monthIdx: new Date().getMonth() };
}

function getMonthTotalDays(monthLabel: string, maxPointDay: number, explicitYear?: number, explicitMonth?: number): number {
  const { year, monthIdx } = resolveYearAndMonthIndex(monthLabel, explicitYear, explicitMonth);
  return Math.max(maxPointDay, new Date(year, monthIdx + 1, 0).getDate());
}

interface ExpenseTrendChartProps {
  points: DailyExpense[];
  monthLabel: string;
  year?: number;
  month?: number;
  onSelectDay?: (day: number) => void;
  onSelectWeekRange?: (startDay: number, endDay: number) => void;
}

export function ExpenseTrendChart({ points, monthLabel, year, month, onSelectDay, onSelectWeekRange }: ExpenseTrendChartProps) {
  const [activeIndex, setActiveIndex] = useState<number | null>(null);
  const [mode, setMode] = useState<'daily' | 'weekly' | 'weekday'>('daily');
  const total = points.at(-1)?.cumulativeAmount ?? points.reduce((sum, p) => sum + p.amount, 0);

  if (points.length === 0 || total === 0) {
    return <p className="py-12 text-sm text-muted">Aún no hay gastos para mostrar en este período.</p>;
  }

  // Derive full-month weekly breakdown from calendar month length
  const { year: resolvedYear, monthIdx: resolvedMonthIdx } = resolveYearAndMonthIndex(monthLabel, year, month);
  const maxRecordedDay = points.length > 0 ? Math.max(...points.map((p) => p.day)) : 30;
  const totalDaysInMonth = getMonthTotalDays(monthLabel, maxRecordedDay, year, month);
  const shortMonth = monthLabel.split(' ')[0]?.slice(0, 3).toLowerCase() ?? '';

  const rawWeeks = [
    { weekNumber: 1, startDay: 1, endDay: Math.min(7, totalDaysInMonth) },
    { weekNumber: 2, startDay: 8, endDay: Math.min(14, totalDaysInMonth) },
    { weekNumber: 3, startDay: 15, endDay: Math.min(21, totalDaysInMonth) },
    { weekNumber: 4, startDay: 22, endDay: Math.min(28, totalDaysInMonth) },
    ...(totalDaysInMonth >= 29 ? [{ weekNumber: 5, startDay: 29, endDay: totalDaysInMonth }] : []),
  ];

  const weeks: WeeklyExpense[] = rawWeeks.map((w) => {
    const weekPoints = points.filter((p) => p.day >= w.startDay && p.day <= w.endDay);
    const amountCents = weekPoints.reduce((sum, p) => sum + Math.round(p.amount * 100), 0);
    const amount = amountCents / 100;
    const percentage = total > 0 ? (amount / total) * 100 : 0;
    const activeEndDay = Math.max(w.startDay, Math.min(w.endDay, maxRecordedDay));
    return {
      weekNumber: w.weekNumber,
      startDay: w.startDay,
      endDay: w.endDay,
      activeEndDay,
      label: `Sem ${w.weekNumber}`,
      dateRangeLabel: `${w.startDay}–${w.endDay}`,
      amount,
      percentage,
    };
  });

  // Daily chart geometry (improved with top spacing so bars never collide with Y-axis label)
  const left = 14;
  const right = 706;
  const top = 28;
  const bottom = 170;

  const maxDailyValue = Math.max(1, ...points.map((p) => p.amount));
  const dailyAverage = points.length > 0 ? total / points.length : 0;
  const showDailyAverageLine = points.length > 1 && dailyAverage > 0 && dailyAverage < maxDailyValue * 0.95;

  // Derive Monday-to-Sunday pattern from recorded daily points
  const weekdayBuckets = WEEKDAYS.map((name, idx) => ({
    index: idx,
    name,
    amountCents: 0,
    activeDays: 0,
  }));
  for (const p of points) {
    const jsDay = new Date(resolvedYear, resolvedMonthIdx, p.day).getDay();
    const mondayFirstIdx = (jsDay + 6) % 7;
    const cents = Math.round(p.amount * 100);
    weekdayBuckets[mondayFirstIdx].amountCents += cents;
    if (cents > 0) weekdayBuckets[mondayFirstIdx].activeDays += 1;
  }
  const weekdays = weekdayBuckets.map((b) => {
    const amount = b.amountCents / 100;
    return {
      ...b,
      amount,
      percentage: total > 0 ? (amount / total) * 100 : 0,
    };
  });
  const maxWeekdayValue = Math.max(1, ...weekdays.map((w) => w.amount));
  const weekdaysWithSpend = weekdays.filter((w) => w.amount > 0);
  const maxWeeklyValue = Math.max(1, ...weeks.map((w) => w.amount));
  const weeksWithSpend = weeks.filter((w) => w.amount > 0);
  const elapsedWeeks = weeks.filter((w) => w.startDay <= maxRecordedDay);
  const weeklyAverageCents = elapsedWeeks.length > 0 ? Math.round((total * 100) / elapsedWeeks.length) : 0;
  const weeklyAverage = weeklyAverageCents / 100;
  const avgLinePct = maxWeeklyValue > 0 ? (weeklyAverage / maxWeeklyValue) * 100 : 0;
  const showAverageMarker = elapsedWeeks.length > 1 && avgLinePct > 0 && avgLinePct < 98;
  const lastActiveWeekIndex = Math.max(0, weeks.reduce((lastIdx, w, idx) => (w.amount > 0 ? idx : lastIdx), 0));

  const xDaily = (index: number) => points.length === 1 ? (left + right) / 2 : left + (index / (points.length - 1)) * (right - left);
  const yDaily = (amount: number) => bottom - (amount / maxDailyValue) * (bottom - top);

  const activePoint = mode === 'daily' && activeIndex !== null ? points[activeIndex] ?? null : null;
  const activeWeek = mode === 'weekly' && activeIndex !== null ? weeks[activeIndex] ?? null : null;

  const canOpenActiveDay = Boolean(onSelectDay && activePoint && activePoint.amount > 0);
  const canOpenActiveWeek = Boolean(onSelectWeekRange && activeWeek && activeWeek.amount > 0);

  const getAxisTicks = () => {
    if (points.length <= 6) {
      return points.map((p, idx) => ({ index: idx, day: p.day }));
    }
    const ticks: { index: number; day: number }[] = [];
    ticks.push({ index: 0, day: points[0].day });

    for (let i = 1; i < points.length - 1; i++) {
      const p = points[i];
      if (p.day % 5 === 0) {
        ticks.push({ index: i, day: p.day });
      }
    }

    const lastIdx = points.length - 1;
    const lastPoint = points[lastIdx];
    const prevTick = ticks[ticks.length - 1];

    if (prevTick && lastPoint.day - prevTick.day < 2) {
      ticks[ticks.length - 1] = { index: lastIdx, day: lastPoint.day };
    } else {
      ticks.push({ index: lastIdx, day: lastPoint.day });
    }

    return ticks;
  };

  const axisTicks = getAxisTicks();

  const handleDailyPointerMove = (event: PointerEvent<SVGSVGElement>) => {
    const svg = event.currentTarget;
    const bounds = svg.getBoundingClientRect();
    const svgX = ((event.clientX - bounds.left) / bounds.width) * 720;
    const nearestIndex = Math.round(((svgX - left) / (right - left)) * (points.length - 1));
    setActiveIndex(Math.max(0, Math.min(points.length - 1, nearestIndex)));
  };

  const handleDailyKeyDown = (event: KeyboardEvent<SVGSVGElement>) => {
    if ((event.key === 'Enter' || event.key === ' ') && canOpenActiveDay && activePoint) {
      event.preventDefault();
      onSelectDay?.(activePoint.day);
      return;
    }
    if (event.key !== 'ArrowLeft' && event.key !== 'ArrowRight') return;
    event.preventDefault();
    const direction = event.key === 'ArrowRight' ? 1 : -1;
    setActiveIndex((current) => Math.max(0, Math.min(points.length - 1, (current ?? points.length - 1) + direction)));
  };

  const handleWeeklyKeyDown = (event: KeyboardEvent<HTMLDivElement>) => {
    if ((event.key === 'Enter' || event.key === ' ') && canOpenActiveWeek && activeWeek) {
      event.preventDefault();
      onSelectWeekRange?.(activeWeek.startDay, activeWeek.activeEndDay);
      return;
    }
    if (event.key !== 'ArrowLeft' && event.key !== 'ArrowRight') return;
    event.preventDefault();
    const direction = event.key === 'ArrowRight' ? 1 : -1;
    setActiveIndex((current) => Math.max(0, Math.min(weeks.length - 1, (current ?? lastActiveWeekIndex) + direction)));
  };

  return (
    <div>
      {/* Header bar */}
      <div className="mb-6 flex flex-wrap items-end justify-between gap-3">
        <div>
          <p className="text-xs font-medium text-muted">
            {mode === 'daily' ? 'Total del período' : 'Gasto mensual consolidado'}
          </p>
          <p className="font-display font-num mt-1 text-2xl font-semibold sm:text-3xl">
            {formatCurrency(total)}
          </p>
        </div>
        <div role="group" aria-label="Vista del gasto" className="inline-flex rounded-xl border border-line bg-canvas p-1">
          {([['daily', 'Diario'], ['weekly', 'Semanal'], ['weekday', 'Lun–Dom']] as const).map(([value, label]) => (
            <button
              type="button"
              key={value}
              aria-pressed={mode === value}
              onClick={() => {
                setMode(value);
                setActiveIndex(null);
              }}
              className={`rounded-lg px-3.5 py-1.5 text-xs font-semibold transition-colors ${
                mode === value ? 'bg-white text-ink shadow-xs' : 'text-muted hover:text-ink'
              }`}
            >
              {label}
            </button>
          ))}
        </div>
      </div>

      {mode === 'daily' ? (
        /* Daily Continuous Chart */
        <div className="relative">
          <svg
            className={`h-auto w-full rounded-xl ${canOpenActiveDay ? 'cursor-pointer' : ''}`}
            viewBox="0 0 720 210"
            role="group"
            tabIndex={0}
            aria-label={`Gasto diario en ${monthLabel}: ${formatCurrency(total)} registrados. Usa las flechas izquierda y derecha para explorar los días.`}
            onFocus={() => setActiveIndex(points.length - 1)}
            onBlur={() => setActiveIndex(null)}
            onKeyDown={handleDailyKeyDown}
            onPointerMove={handleDailyPointerMove}
            onPointerDown={handleDailyPointerMove}
            onPointerLeave={() => setActiveIndex(null)}
            onClick={() => {
              if (canOpenActiveDay && activePoint) onSelectDay?.(activePoint.day);
            }}
          >
            <line x1={left} y1={bottom} x2={right} y2={bottom} stroke="var(--color-line)" strokeWidth="1" />
            <line x1={left} y1={yDaily(maxDailyValue / 2)} x2={right} y2={yDaily(maxDailyValue / 2)} stroke="var(--color-line)" strokeDasharray="3 5" />
            {showDailyAverageLine && (
              <g pointerEvents="none">
                <line
                  data-testid="daily-average-line"
                  x1={left}
                  y1={yDaily(dailyAverage)}
                  x2={right}
                  y2={yDaily(dailyAverage)}
                  stroke="var(--color-ink)"
                  strokeOpacity="0.35"
                  strokeWidth="1"
                  strokeDasharray="4 4"
                />
                <text
                  x={right}
                  y={Math.max(24, yDaily(dailyAverage) - 5)}
                  textAnchor="end"
                  fill="var(--color-muted)"
                  fontSize="10"
                  fontWeight="600"
                >
                  Prom. {formatCurrency(dailyAverage)}
                </text>
              </g>
            )}

            {/* Daily Bars */}
            {points.map((point, index) => {
              const width = Math.min(32, ((right - left) / points.length) * 0.66);
              const barY = yDaily(point.amount);
              const barHeight = Math.max(point.amount > 0 ? 2 : 0, bottom - barY);
              const isSelected = activeIndex === index;

              return (
                <rect
                  key={point.day}
                  x={xDaily(index) - width / 2}
                  y={barY}
                  width={width}
                  height={barHeight}
                  rx="3"
                  fill="var(--color-brand)"
                  fillOpacity={isSelected ? 1 : 0.6}
                  className={onSelectDay && point.amount > 0 ? 'cursor-pointer transition-opacity' : 'transition-opacity'}
                  onClick={(event) => {
                    if (onSelectDay && point.amount > 0) {
                      event.stopPropagation();
                      onSelectDay(point.day);
                    }
                  }}
                />
              );
            })}

            {/* Active Highlight Line */}
            {activePoint && activeIndex !== null && (
              <g pointerEvents="none">
                <line x1={xDaily(activeIndex)} y1={top} x2={xDaily(activeIndex)} y2={bottom} stroke="var(--color-brand)" strokeDasharray="4 5" opacity="0.45" />
                <circle cx={xDaily(activeIndex)} cy={yDaily(activePoint.amount)} r="5" fill="var(--color-brand)" stroke="white" strokeWidth="2" />
              </g>
            )}

            {/* Axis Labels */}
            <g fill="var(--color-muted)" fontSize="11" fontFamily="inherit" pointerEvents="none">
              <text x={left} y="14" fontWeight="500">{formatCurrency(maxDailyValue)}</text>
              {axisTicks.map((tick) => {
                const posX = xDaily(tick.index);
                return (
                  <g key={tick.day}>
                    <line x1={posX} y1={bottom} x2={posX} y2={bottom + 4} stroke="var(--color-line)" strokeWidth="1.5" />
                    <text
                      x={posX}
                      y={bottom + 18}
                      textAnchor={tick.index === 0 ? 'start' : tick.index === points.length - 1 ? 'end' : 'middle'}
                    >
                      {tick.day}
                    </text>
                  </g>
                );
              })}
            </g>
          </svg>

          {/* Daily Hover/Focus Tooltip */}
          {activePoint && activeIndex !== null && (
            <div
              role="status"
              aria-live="polite"
              className="pointer-events-none absolute z-10 min-w-44 rounded-xl border border-line bg-white px-3 py-2.5 text-xs shadow-lg"
              style={{
                left: `clamp(7rem, ${(xDaily(activeIndex) / 720) * 100}%, calc(100% - 7rem))`,
                top: `${(yDaily(activePoint.amount) / 210) * 100}%`,
                transform: yDaily(activePoint.amount) < 65
                  ? 'translate(-50%, 14px)'
                  : 'translate(-50%, calc(-100% - 14px))',
              }}
            >
              <p className="font-semibold text-ink">{activePoint.day} de {monthLabel}</p>
              <p className="font-num mt-1 text-muted">Gasto del día: <span className="font-semibold text-ink">{formatCurrency(activePoint.amount)}</span></p>
              <p className="font-num mt-0.5 text-muted">Porcentaje del mes: <span className="font-semibold text-brand">{(total > 0 ? (activePoint.amount / total) * 100 : 0).toFixed(1)}%</span></p>
              {canOpenActiveDay && <p className="mt-1.5 font-semibold text-brand">Clic para ver movimientos →</p>}
            </div>
          )}
        </div>
      ) : mode === 'weekly' ? (
        /* Clean Weekly Horizontal Pacing Breakdown */
        <div>
          <div
            role="group"
            tabIndex={0}
            aria-label={`Gasto semanal en ${monthLabel}: ${formatCurrency(total)} registrados. Usa las flechas izquierda y derecha para explorar las semanas.`}
            onFocus={() => setActiveIndex(lastActiveWeekIndex)}
            onBlur={() => setActiveIndex(null)}
            onKeyDown={handleWeeklyKeyDown}
            className="divide-y divide-line/60 rounded-xl focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brand"
          >
            {weeks.map((week, index) => {
              const hasSpend = week.amount > 0;
              const isHighest = weeksWithSpend.length > 1 && hasSpend && week.amount === maxWeeklyValue;
              const isSelected = activeIndex === index;
              const isClickable = Boolean(onSelectWeekRange && hasSpend);
              const fillPct = hasSpend && maxWeeklyValue > 0
                ? Math.min(100, Math.max(4, (week.amount / maxWeeklyValue) * 100))
                : 0;

              return (
                <div
                  key={week.weekNumber}
                  role="button"
                  tabIndex={isClickable ? 0 : -1}
                  aria-disabled={!isClickable}
                  aria-label={`Semana ${week.weekNumber} (${week.dateRangeLabel} de ${monthLabel}): ${formatCurrency(week.amount)}`}
                  onClick={() => {
                    if (isClickable) onSelectWeekRange?.(week.startDay, week.activeEndDay);
                  }}
                  onKeyDown={(event) => {
                    if ((event.key === 'Enter' || event.key === ' ') && isClickable) {
                      event.preventDefault();
                      onSelectWeekRange?.(week.startDay, week.activeEndDay);
                    }
                  }}
                  onMouseEnter={() => setActiveIndex(index)}
                  onMouseLeave={() => setActiveIndex(null)}
                  className={`group flex flex-col gap-2 py-3.5 first:pt-1 last:pb-1 transition-colors sm:flex-row sm:items-center sm:gap-5 ${
                    isClickable ? 'cursor-pointer' : 'cursor-default'
                  }`}
                >
                  {/* Left: Week label, date range & peak badge */}
                  <div className="flex items-center justify-between sm:w-44 sm:shrink-0 sm:justify-start sm:gap-2.5">
                    <div className="flex items-baseline gap-2">
                      <span className={`text-sm font-semibold ${hasSpend ? (isClickable ? 'text-ink group-hover:text-brand' : 'text-ink') : 'text-muted'}`}>
                        Sem {week.weekNumber}
                      </span>
                      <span className="font-num text-xs text-muted">
                        {week.dateRangeLabel} {shortMonth}
                      </span>
                    </div>
                    {isHighest && (
                      <span className="rounded-full bg-brand/10 px-2 py-0.5 text-[10px] font-semibold text-brand">
                        Mayor
                      </span>
                    )}
                  </div>

                  {/* Center: Crisp native CSS horizontal bar with optional average marker */}
                  <div className="relative flex-1 py-1" aria-hidden="true">
                    <div className="h-2.5 w-full overflow-hidden rounded-full bg-canvas">
                      <div
                        data-testid="weekly-bar-fill"
                        className="h-full rounded-full bg-brand transition-[width,opacity] duration-300"
                        style={{
                          width: `${fillPct}%`,
                          opacity: isSelected ? 1 : 0.85,
                        }}
                      />
                    </div>
                    {showAverageMarker && (
                      <div
                        className="pointer-events-none absolute top-0 bottom-0 z-10 w-0.5 border-l-2 border-dashed border-ink/35"
                        style={{ left: `${avgLinePct}%` }}
                      />
                    )}
                  </div>

                  {/* Right: Formatted amount & monthly share */}
                  <div className="flex items-baseline justify-between gap-3 sm:w-40 sm:shrink-0 sm:justify-end">
                    <span className={`font-display font-num text-sm font-semibold ${hasSpend ? 'text-ink' : 'text-muted'}`}>
                      {formatCurrency(week.amount)}
                    </span>
                    <span className="font-num w-12 text-right text-xs text-muted">
                      {week.percentage.toFixed(1)}%
                    </span>
                  </div>
                </div>
              );
            })}

            {/* Active Screen Reader Status */}
            {activeWeek && activeIndex !== null && (
              <div role="status" aria-live="polite" className="sr-only">
                <p>Semana {activeWeek.weekNumber} ({activeWeek.dateRangeLabel} de {monthLabel})</p>
                <p>{formatCurrency(activeWeek.amount)}</p>
                <p>{activeWeek.percentage.toFixed(1)}% del mes</p>
                {canOpenActiveWeek && <p>Clic para ver movimientos de la semana →</p>}
              </div>
            )}
          </div>

          {/* Benchmark Legend & Summary Footer */}
          <div className="mt-4 flex flex-wrap items-center justify-between gap-3 border-t border-line pt-3.5 text-xs text-muted">
            <div className="flex items-center gap-4">
              <div className="flex items-center gap-1.5">
                <span className="h-2 w-2 rounded-full bg-brand" />
                <span>Gasto semanal</span>
              </div>
              {elapsedWeeks.length > 1 ? (
                <div className="flex items-center gap-1.5">
                  <span className="h-3 w-0.5 border-l-2 border-dashed border-ink/40" />
                  <span>
                    Promedio semanal: <strong className="font-num font-semibold text-ink">{formatCurrency(weeklyAverage)}</strong>
                  </span>
                </div>
              ) : (
                <span>1 de {weeks.length} semanas con registros en el período</span>
              )}
            </div>
            {onSelectWeekRange && (
              <span className="text-[11px] text-muted">
                Haz clic en una semana con gastos para ver sus movimientos
              </span>
            )}
          </div>
        </div>
      ) : (
        /* Monday-to-Sunday Weekday Pattern Breakdown */
        <div>
          <div
            role="group"
            aria-label={`Gasto por día de la semana en ${monthLabel}: ${formatCurrency(total)} registrados.`}
            className="divide-y divide-line/60"
          >
            {weekdays.map((wd) => {
              const hasSpend = wd.amount > 0;
              const isHighest = weekdaysWithSpend.length > 1 && hasSpend && wd.amount === maxWeekdayValue;
              const fillPct = hasSpend && maxWeekdayValue > 0
                ? Math.min(100, Math.max(4, (wd.amount / maxWeekdayValue) * 100))
                : 0;

              return (
                <div
                  key={wd.name}
                  className="flex flex-col gap-2 py-3.5 first:pt-1 last:pb-1 sm:flex-row sm:items-center sm:gap-5"
                >
                  <div className="flex items-center justify-between sm:w-48 sm:shrink-0 sm:justify-start sm:gap-2.5">
                    <div className="flex items-baseline gap-2">
                      <span className={`text-sm font-semibold ${hasSpend ? 'text-ink' : 'text-muted'}`}>
                        {wd.name}
                      </span>
                      <span className="font-num text-xs text-muted">
                        {wd.activeDays === 0 ? 'Sin gastos' : `${wd.activeDays} ${wd.activeDays === 1 ? 'día' : 'días'}`}
                      </span>
                    </div>
                    {isHighest && (
                      <span className="rounded-full bg-brand/10 px-2 py-0.5 text-[10px] font-semibold text-brand">
                        Mayor
                      </span>
                    )}
                  </div>

                  <div className="relative flex-1 py-1" aria-hidden="true">
                    <div className="h-2.5 w-full overflow-hidden rounded-full bg-canvas">
                      <div
                        data-testid="weekday-bar-fill"
                        className="h-full rounded-full bg-brand/85 transition-[width] duration-300"
                        style={{ width: `${fillPct}%` }}
                      />
                    </div>
                  </div>

                  <div className="flex items-baseline justify-between gap-3 sm:w-40 sm:shrink-0 sm:justify-end">
                    <span className={`font-display font-num text-sm font-semibold ${hasSpend ? 'text-ink' : 'text-muted'}`}>
                      {formatCurrency(wd.amount)}
                    </span>
                    <span className="font-num w-12 text-right text-xs text-muted">
                      {wd.percentage.toFixed(1)}%
                    </span>
                  </div>
                </div>
              );
            })}
          </div>

          <div className="mt-4 flex flex-wrap items-center justify-between gap-3 border-t border-line pt-3.5 text-xs text-muted">
            <div className="flex items-center gap-1.5">
              <span className="h-2 w-2 rounded-full bg-brand" />
              <span>Gasto acumulado según el día de la semana en {monthLabel}</span>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
