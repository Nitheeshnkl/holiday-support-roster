import { el, clear } from '../../utils/dom.js';
import { formatIsoDate, formatDateTimeUtc, formatMonthHeading, formatWeekday, getTodayIsoInZone, toDateTimeLocalValue, fromDateTimeLocalValue } from '../../utils/date.js';
import { bindFormValidation, applyServerFieldErrors, clearServerFieldErrors } from '../../utils/validation.js';
import { createField } from '../../components/form-controls.js';
import { createAlert, createEmptyState, createSkeleton, showToast } from '../../components/alert.js';
import { createDataTable } from '../../components/data-table.js';
import { createPagination } from '../../components/pagination.js';
import { createStatusBadge } from '../../components/status-badge.js';
import { hasPermission, hasRole, hasScope } from '../../state/session-store.js';
import { resolveIfMatch } from '../../api/client.js';
import * as holidaysApi from '../../api/holidays.js';
import * as employeesApi from '../../api/employees.js';
import { isAbortError } from '../../api/errors.js';
import { formatEnumLabel } from '../../utils/format.js';

export async function renderHolidaysPage({ container, navigate, signal }) {
  let fromDate = '';
  let toDate = '';
  let page = 0;
  let pageSize = 25;
  let viewMode = 'list';

  const canManage = hasPermission('CALENDAR.MANAGE');
  const canBulkImport = hasRole('ADMIN') && canManage;
  const listHost = el('div', { className: 'stack' });

  const filterForm = el(
    'form',
    { className: 'filter-bar', method: 'GET' },
    createField({ name: 'fromDate', label: 'From date', type: 'date' }),
    createField({ name: 'toDate', label: 'To date', type: 'date' }),
    el('button', { type: 'submit', className: 'btn btn-primary' }, 'Filter')
  );

  filterForm.addEventListener(
    'submit',
    (e) => {
      e.preventDefault();
      const fd = new FormData(filterForm);
      fromDate = String(fd.get('fromDate') || '');
      toDate = String(fd.get('toDate') || '');
      page = 0;
      load();
    },
    { signal }
  );

  const listBtn = el('button', { type: 'button', role: 'tab', className: 'tab-btn', 'aria-selected': 'true' }, 'List view');
  const calBtn = el('button', { type: 'button', role: 'tab', className: 'tab-btn', 'aria-selected': 'false' }, 'Month schedule');

  let latestData = null;

  listBtn.addEventListener(
    'click',
    () => {
      viewMode = 'list';
      listBtn.setAttribute('aria-selected', 'true');
      calBtn.setAttribute('aria-selected', 'false');
      if (latestData) renderData(latestData);
      else load();
    },
    { signal }
  );
  calBtn.addEventListener(
    'click',
    () => {
      viewMode = 'calendar';
      calBtn.setAttribute('aria-selected', 'true');
      listBtn.setAttribute('aria-selected', 'false');
      if (latestData) renderData(latestData);
      else load();
    },
    { signal }
  );

  const bulkPanel = el('section', { className: 'panel stack', hidden: true });
  let csvText = '';
  let previewData = null;

  const renderBulkPanel = () => {
    clear(bulkPanel);
    const fileInput = el('input', {
      type: 'file',
      accept: '.csv,text/csv',
      className: 'input',
      id: 'bulk-holiday-csv-input',
    });
    const dupSelect = el(
      'select',
      { className: 'select', id: 'bulk-duplicate-mode' },
      el('option', { value: 'SKIP' }, 'Skip duplicate dates (recommended)'),
      el('option', { value: 'UPDATE_EXISTING' }, 'Update existing pre-publication holidays')
    );
    const previewBtn = el('button', { type: 'button', className: 'btn btn-secondary', disabled: !csvText }, 'Preview CSV');
    const commitBtn = el('button', { type: 'button', className: 'btn btn-primary', disabled: !previewData }, 'Confirm & import');
    const previewHost = el('div', { className: 'stack-sm' });

    fileInput.addEventListener(
      'change',
      async () => {
        const f = fileInput.files?.[0];
        if (!f) return;
        csvText = await f.text();
        previewData = null;
        previewBtn.disabled = !csvText.trim();
        commitBtn.disabled = true;
        clear(previewHost);
      },
      { signal }
    );

    previewBtn.addEventListener(
      'click',
      async () => {
        if (!csvText.trim()) return;
        clear(previewHost);
        previewBtn.disabled = true;
        try {
          previewData = await holidaysApi.previewHolidayImport(csvText);
          commitBtn.disabled = false;
          previewHost.appendChild(
            createAlert({
              variant: previewData.invalidCount > 0 ? 'warning' : 'info',
              title: `Preview: ${previewData.totalRows} row(s)`,
              message: `Valid: ${previewData.validCount} · Duplicates: ${previewData.duplicateCount} · Invalid: ${previewData.invalidCount}`,
            })
          );
          previewHost.appendChild(
            createDataTable({
              caption: 'Bulk holiday import preview',
              columns: [
                { key: 'rowNumber', label: 'Row' },
                { key: 'holidayName', label: 'Holiday' },
                { key: 'holidayDateRaw', label: 'Date' },
                { key: 'primaryRequired', label: 'Primary' },
                { key: 'standbyRequired', label: 'Standby' },
                { key: 'validationStatus', label: 'Validation', render: (r) => createStatusBadge(r.validationStatus) },
                { key: 'message', label: 'Details' },
              ],
              rows: previewData.rows || [],
            })
          );
        } catch (err) {
          previewHost.appendChild(createAlert({ variant: 'error', title: 'Preview failed', message: err.message, correlationId: err.correlationId }));
        } finally {
          previewBtn.disabled = false;
        }
      },
      { signal }
    );

    commitBtn.addEventListener(
      'click',
      async () => {
        if (!csvText.trim()) return;
        commitBtn.disabled = true;
        try {
          const result = await holidaysApi.commitHolidayImport(csvText, dupSelect.value);
          clear(previewHost);
          previewHost.appendChild(
            createAlert({
              variant: result.failedCount > 0 ? 'warning' : 'success',
              title: 'Bulk import complete',
              message: `Created: ${result.createdCount} · Updated: ${result.updatedCount} · Skipped: ${result.skippedCount} · Failed: ${result.failedCount}`,
            })
          );
          if (result.errorReportCsv) {
            const errBtn = el('button', { type: 'button', className: 'btn btn-secondary btn-sm' }, 'Download error report CSV');
            errBtn.addEventListener('click', () => {
              const blob = new Blob([result.errorReportCsv], { type: 'text/csv;charset=utf-8' });
              const a = document.createElement('a');
              a.href = URL.createObjectURL(blob);
              a.download = 'holiday_import_errors.csv';
              a.click();
            }, { signal });
            previewHost.appendChild(errBtn);
          }
          showToast(`Imported ${result.createdCount} holiday(s).`, { variant: 'success' });
          await load();
        } catch (err) {
          previewHost.appendChild(createAlert({ variant: 'error', title: 'Import failed', message: err.message, correlationId: err.correlationId }));
          commitBtn.disabled = false;
        }
      },
      { signal }
    );

    bulkPanel.append(
      el('h2', {}, 'Bulk import office holidays (CSV)'),
      el('p', { className: 'muted' }, 'Download the CSV template, upload your holiday file, preview validation results, and confirm to save.'),
      el(
        'div',
        { className: 'cluster' },
        el('a', { href: '/api/v2/holidays/import-template', className: 'btn btn-secondary btn-sm', download: 'holiday_import_template.csv' }, 'Download CSV template'),
        fileInput,
        dupSelect,
        previewBtn,
        commitBtn
      ),
      previewHost
    );
  };

  if (canBulkImport) renderBulkPanel();

  const toggleBulkBtn = el('button', { type: 'button', className: 'btn btn-secondary' }, 'Bulk import CSV');
  toggleBulkBtn.addEventListener('click', () => {
    bulkPanel.hidden = !bulkPanel.hidden;
  }, { signal });

  container.append(
    el(
      'div',
      { className: 'page-header' },
      el(
        'div',
        { className: 'page-header__title-group' },
        el('h1', { id: 'main-heading', tabindex: '-1' }, 'Holidays'),
        el('p', { className: 'muted' }, 'Date-ordered holiday calendar and explicit per-holiday Primary and Standby staffing counts.')
      ),
      canBulkImport
        ? el(
            'div',
            { className: 'page-header__actions' },
            toggleBulkBtn,
            el(
              'a',
              {
                href: '/holidays/new',
                className: 'btn btn-primary',
                onClick: (e) => {
                  e.preventDefault();
                  navigate('/holidays/new');
                },
              },
              'Configure holiday'
            )
          )
        : null
    ),
    ...(canBulkImport ? [bulkPanel] : []),
    el('search', {}, filterForm),
    el('div', { className: 'tablist', role: 'tablist', 'aria-label': 'Holiday view mode' }, listBtn, calBtn),
    listHost
  );

  const renderData = (data) => {
    clear(listHost);
    const items = [...(data?.items || [])].sort((a, b) =>
      String(a.holidayDate).localeCompare(String(b.holidayDate))
    );

    if (!items.length) {
      listHost.appendChild(
        createEmptyState({
          title: 'No holidays in this date range',
          description: canManage
            ? 'Configure a holiday with explicit Primary (>=1) and Standby (>=0) counts before generating a roster.'
            : 'No holidays match your current filter.',
          actionLabel: canManage ? 'Configure holiday' : '',
          actionHref: canManage ? '/holidays/new' : '',
          onAction: canManage ? () => navigate('/holidays/new') : null,
        })
      );
      return;
    }

    if (viewMode === 'calendar') {
      const grouped = new Map();
      for (const h of items) {
        const heading = formatMonthHeading(h.holidayDate);
        if (!grouped.has(heading)) grouped.set(heading, []);
        grouped.get(heading).push(h);
      }

      for (const [monthLabel, monthItems] of grouped.entries()) {
        listHost.appendChild(
          el(
            'section',
            { className: 'month-group', 'aria-label': monthLabel },
            el('h2', {}, monthLabel),
            el(
              'div',
              { className: 'month-group__grid' },
              monthItems.map((h) =>
                el(
                  'article',
                  { className: 'holiday-card' },
                  el('span', { className: 'muted' }, formatIsoDate(h.holidayDate)),
                  el(
                    'h3',
                    {},
                    (() => {
                      const isStub = String(h.id || '').startsWith('recurring-');
                      const href = isStub
                        ? `/holidays/new?date=${encodeURIComponent(h.holidayDate)}`
                        : `/holidays/${h.id}`;
                      return el(
                        'a',
                        {
                          href,
                          onClick: (e) => {
                            e.preventDefault();
                            navigate(href);
                          },
                        },
                        h.name || 'Holiday'
                      );
                    })()
                  ),
                  el('div', { className: 'cluster' }, createStatusBadge(h.status || 'ACTIVE')),
                  el('p', { className: 'muted' }, `Assigned: ${(h.assignedEmployeeNames || []).filter(Boolean).join(', ') || 'UNSCHEDULED (outside active roster period or pending reconciliation)'}`),
                  el('p', { className: 'muted' }, `Primary required: ${h.primaryCount ?? 0} · Standby required: ${h.standbyCount ?? 0}`)
                )
              )
            )
          )
        );
      }
    } else {
      listHost.appendChild(
        createDataTable({
          caption: 'Configured holidays',
          columns: [
            {
              key: 'name',
              label: 'Holiday',
              isRowHeader: true,
              render: (h) => {
                const isStub = String(h.id || '').startsWith('recurring-');
                const href = isStub
                  ? `/holidays/new?date=${encodeURIComponent(h.holidayDate)}`
                  : `/holidays/${h.id}`;
                return el(
                  'a',
                  {
                    href,
                    onClick: (e) => {
                      e.preventDefault();
                      navigate(href);
                    },
                  },
                  h.name || 'Holiday'
                );
              },
            },
            { key: 'holidayDate', label: 'Date', render: (h) => formatIsoDate(h.holidayDate) },
            { key: 'primaryCount', label: 'Primary count' },
            { key: 'standbyCount', label: 'Standby count' },
            {
              key: 'assignedEmployeeNames',
              label: 'Assigned employees',
              render: (h) =>
                (h.assignedEmployeeNames || []).filter(Boolean).join(', ') ||
                'UNSCHEDULED (outside active roster period or pending reconciliation)',
            },
            {
              key: 'dutyWindowStart',
              label: 'Duty window (UTC)',
              render: (h) =>
                h.dutyWindowStart || h.dutyWindowEnd
                  ? `${formatDateTimeUtc(h.dutyWindowStart)} – ${formatDateTimeUtc(h.dutyWindowEnd)}`
                  : 'Default full day',
            },
            { key: 'status', label: 'Status', render: (h) => createStatusBadge(h.status || 'ACTIVE') },
            {
              key: 'actions',
              label: 'Actions',
              render: (h) => {
                const isStub = String(h.id || '').startsWith('recurring-');
                const href = isStub
                  ? `/holidays/new?date=${encodeURIComponent(h.holidayDate)}`
                  : `/holidays/${h.id}`;
                return el(
                  'a',
                  {
                    href,
                    className: 'btn btn-secondary btn-sm',
                    onClick: (e) => {
                      e.preventDefault();
                      navigate(href);
                    },
                  },
                  isStub ? 'Schedule holiday' : (canManage ? 'Inspect / Edit' : 'Inspect')
                );
              },
            },
          ],
          rows: items,
        })
      );
    }

    listHost.appendChild(
      createPagination({
        page: data.page,
        onPageChange: (next) => {
          page = next;
          load();
        },
        onPageSizeChange: (nextSize) => {
          pageSize = nextSize;
          page = 0;
          load();
        },
      })
    );
  };

  const load = async () => {
    clear(listHost);
    listHost.appendChild(createSkeleton({ rows: 5, label: 'Loading holidays…' }));
    try {
      const [data, recurring] = await Promise.all([
        holidaysApi.listHolidays({
          fromDate: fromDate || undefined,
          toDate: toDate || undefined,
          page,
          pageSize,
          signal,
        }),
        holidaysApi.listRecurringHolidays({
          fromDate: fromDate || undefined,
          toDate: toDate || undefined,
          signal,
        }).catch(() => ({ items: [] })),
      ]);
      if (signal?.aborted) return;
      const recurringItems = (recurring?.items || []).map((item) => ({
        id: `recurring-${item.holidayDate}`,
        name: formatEnumLabel(item.classification),
        holidayDate: item.holidayDate,
        recurringClassification: item.classification,
        primaryCount: 0,
        standbyCount: 0,
        status: 'ACTIVE',
      }));
      const existingDates = new Set((data?.items || []).map((item) => item.holidayDate));
      data.items = [
        ...(data?.items || []),
        ...recurringItems.filter((item) => !existingDates.has(item.holidayDate)),
      ];
      latestData = data;
      renderData(data);
    } catch (err) {
      if (isAbortError(err)) return;
      clear(listHost);
      listHost.appendChild(
        createAlert({
          variant: 'error',
          title: 'Failed to load holidays',
          message: err.message,
          correlationId: err.correlationId,
          actionLabel: 'Retry',
          onAction: load,
        })
      );
    }
  };

  await load();
}

export async function renderHolidayDetailPage({ container, params, query, navigate, signal }) {
  const isNew = !params?.holidayId;
  const canManage = hasPermission('CALENDAR.MANAGE');
  const host = el('div', { className: 'stack' });
  container.appendChild(host);
  let employeeOptions = [];
  let teamOptions = [];
  let defaultHolidayDate = '';
  if (isNew) {
    const inheritedDate = String(query?.get('date') || '').trim();
    try {
      const settings = await employeesApi.getOrganizationSettings({ signal });
      defaultHolidayDate = inheritedDate || getTodayIsoInZone(settings?.timezoneId);
    } catch {
      defaultHolidayDate = inheritedDate || getTodayIsoInZone();
    }
  }
  const isRotationEligibleOnDate = (employee, dateStr) => {
    if (!employee || employee.active === false) return false;
    const roleUpper = String(employee.roleCode || employee.role || '').toUpperCase();
    const rolesUpper = Array.isArray(employee.roles) ? employee.roles.map((r) => String(r).toUpperCase()) : [];
    if (roleUpper === 'ADMIN' || roleUpper === 'MANAGER' || rolesUpper.includes('ADMIN') || rolesUpper.includes('MANAGER')) {
      return false;
    }
    if (!employee.rotationEligibleFrom) return false;
    if (dateStr) {
      if (employee.rotationEligibleFrom > dateStr) return false;
      if (employee.rotationEligibleTo && employee.rotationEligibleTo < dateStr) return false;
      if (employee.employmentStartDate && employee.employmentStartDate > dateStr) return false;
      if (employee.employmentEndDate && employee.employmentEndDate < dateStr) return false;
    }
    return true;
  };
  const toEmployeeOption = (employee) => ({
    value: String(employee.id),
    label: `${employee.displayName || `${employee.firstName || ''} ${employee.lastName || ''}`.trim() || employee.employeeCode || `Employee #${employee.id}`} · ${employee.employeeCode || ''}${employee.teamName ? ` (${employee.teamName})` : ''}`,
    raw: employee,
  });

  if (canManage) {
    try {
      const [employeesRes, teamsRes] = await Promise.all([
        employeesApi.listEmployees({ page: 0, pageSize: 100, active: true, signal }),
        hasScope('ORG') || hasScope('TEAM')
          ? employeesApi.listTeams({ page: 0, pageSize: 100, signal })
          : Promise.resolve({ items: [] }),
      ]);
      employeeOptions = (employeesRes?.items || [])
        .filter((employee) => isRotationEligibleOnDate(employee, defaultHolidayDate))
        .map(toEmployeeOption);
      teamOptions = (teamsRes?.items || []).map((team) =>
        ({ value: String(team.id), label: team.name || `Team #${team.id}` }));
    } catch (err) {
      employeeOptions = [];
      teamOptions = [];
    }
  }

  let existing = null;
  if (!isNew) {
    if (!/^\d+$/.test(String(params.holidayId || ''))) {
      host.append(
        el('h1', { id: 'main-heading', tabindex: '-1' }, 'Holiday unavailable'),
        createAlert({
          variant: 'warning',
          title: 'Invalid holiday identifier',
          message: 'Select a valid configured holiday from the Holidays list or Calendar.',
          actionLabel: 'View holidays',
          onAction: () => navigate('/holidays'),
        })
      );
      return;
    }
    host.appendChild(createSkeleton({ rows: 4, label: 'Loading holiday…' }));
    try {
      existing = await holidaysApi.getHoliday(params.holidayId, { signal });
      if (signal?.aborted) return;
      clear(host);
    } catch (err) {
      if (isAbortError(err)) return;
      clear(host);
      host.append(
        el('h1', { id: 'main-heading', tabindex: '-1' }, 'Holiday unavailable'),
        createAlert({
          variant: err.status === 404 ? 'warning' : 'error',
          title: err.status === 404 ? 'Holiday not found' : 'Load failed',
          message: err.message || 'The requested holiday could not be loaded.',
          correlationId: err.correlationId,
        })
      );
      return;
    }
  }

  const header = el(
    'div',
    { className: 'page-header' },
    el(
      'div',
      { className: 'page-header__title-group' },
      el(
        'h1',
        { id: 'main-heading', tabindex: '-1' },
        isNew ? 'Configure new holiday' : existing.name
      ),
      existing ? el('div', { className: 'cluster' }, createStatusBadge(existing.status || 'ACTIVE')) : null
    )
  );

  const policyAlert = createAlert({
    variant: 'info',
    title: 'Explicit staffing & post-publication rule (FDR-04 / FDR-10)',
    message:
      'Primary count (>= 1) and Standby count (>= 0) must be specified explicitly. Saving a holiday change automatically updates and publishes the roster.',
  });

  if (!canManage && !isNew) {
    host.append(
      header,
      policyAlert,
      el(
        'section',
        { className: 'panel' },
        el(
          'dl',
          { className: 'kv-grid' },
          el('div', { className: 'kv-item' }, el('dt', {}, 'Date'), el('dd', {}, formatIsoDate(existing.holidayDate))),
          el('div', { className: 'kv-item' }, el('dt', {}, 'Primary required'), el('dd', {}, String(existing.primaryCount))),
          el('div', { className: 'kv-item' }, el('dt', {}, 'Standby required'), el('dd', {}, String(existing.standbyCount))),
          el('div', { className: 'kv-item' }, el('dt', {}, 'Assigned employees'), el('dd', {},
            (existing.assignedEmployeeNames || []).filter(Boolean).join(', ') || 'Not yet assigned')),
          el('div', { className: 'kv-item' }, el('dt', {}, 'Duty window start'), el('dd', {}, formatDateTimeUtc(existing.dutyWindowStart))),
          el('div', { className: 'kv-item' }, el('dt', {}, 'Duty window end'), el('dd', {}, formatDateTimeUtc(existing.dutyWindowEnd)))
        )
      )
    );
    return;
  }

  const errorBox = el('div', { className: 'stack-sm' });
  const submitBtn = el(
    'button',
    { type: 'submit', className: 'btn btn-primary' },
    isNew ? 'Create holiday' : 'Save Changes'
  );

  // IMPORTANT (FDR-04): Do NOT set default values for primaryCount / standbyCount on creation
  const form = el(
    'form',
    { className: 'panel stack', novalidate: true },
    errorBox,
    el(
      'div',
      { className: 'form-grid' },
      createField({
        name: 'name',
        label: 'Holiday name',
        value: existing?.name || '',
        required: true,
        maxlength: 160,
      }),
      createField({
        name: 'holidayDate',
        label: 'Holiday date',
        type: 'date',
        value: existing?.holidayDate || defaultHolidayDate,
        required: true,
      }),
      createField({
        name: 'category',
        label: 'Category (optional)',
        value: existing?.category || '',
        maxlength: 60,
        placeholder: 'e.g. PUBLIC, COMPANY',
      }),
      createField({
        name: 'description',
        label: 'Description (optional)',
        value: existing?.description || '',
        maxlength: 500,
      })
    ),
    el(
      'fieldset',
      { className: 'field-group' },
      el('legend', {}, 'Explicit staffing counts'),
      el(
        'div',
        { className: 'form-grid' },
        createField({
          name: 'primaryCount',
          label: 'Primary count',
          type: 'number',
          min: 1,
          step: 1,
          value: existing?.primaryCount != null ? String(existing.primaryCount) : '',
          required: true,
          hint: 'Required >= 1. No default is inferred.',
        }),
        createField({
          name: 'standbyCount',
          label: 'Standby count',
          type: 'number',
          min: 0,
          step: 1,
          value: existing?.standbyCount != null ? String(existing.standbyCount) : '',
          required: true,
          hint: 'Explicit count >= 0 (enter 0 if no backup standby is needed).',
        })
      )
    ),
    el(
      'fieldset',
      { className: 'field-group' },
      el('legend', {}, 'Assignment'),
      createField({
        name: 'assignmentMode',
        label: 'Assignment mode',
        type: 'select',
        required: true,
        value: 'SYSTEM',
        options: [
          { value: 'SYSTEM', label: 'System-generated assignment' },
          { value: 'MANUAL', label: 'Direct/manual assignment' },
        ],
      }),
      el(
        'div',
        { className: 'form-grid' },
        createField({
          name: 'assignmentTeamId',
          label: 'Filter selected employees by team (optional)',
          type: teamOptions.length ? 'select' : 'text',
          options: [{ value: '', label: 'All allowed employees' }, ...teamOptions],
        }),
        el(
          'div',
          { id: 'manual-assignment-container', className: 'field stack-sm' },
          el('span', { className: 'field__label' }, 'Directly assigned employees'),
          el('input', {
            id: 'manual-employee-search',
            type: 'search',
            className: 'input',
            placeholder: 'Search employee name or code',
            'aria-label': 'Search eligible employees',
          }),
          el('div', { id: 'manual-selected-employees', className: 'cluster', 'aria-live': 'polite' }),
          el('div', {
            id: 'manual-employee-list',
            className: 'stack-xs',
            style: 'max-height: 220px; overflow-y: auto; border: 1px solid var(--border, #d0d7de); border-radius: 6px; padding: 8px;',
            role: 'group',
            'aria-label': 'Eligible employees',
          }),
          el('select', {
            id: 'manualEmployeeIds',
            name: 'manualEmployeeIds',
            className: 'select',
            multiple: true,
            hidden: true,
            'aria-hidden': 'true',
          }),
          el('small', { id: 'manual-assignment-hint', className: 'muted' },
            'Select the exact number of Primary and Standby employees. Selections are preserved when switching teams or searching.')
        )
      )
    ),
    el(
      'fieldset',
      { className: 'field-group' },
      el('legend', {}, 'Optional duty window (UTC)'),
      el(
        'div',
        { className: 'form-grid' },
        createField({
          name: 'dutyWindowStart',
          label: 'Duty window start (UTC)',
          type: 'datetime-local',
          value: toDateTimeLocalValue(existing?.dutyWindowStart),
        }),
        createField({
          name: 'dutyWindowEnd',
          label: 'Duty window end (UTC)',
          type: 'datetime-local',
          value: toDateTimeLocalValue(existing?.dutyWindowEnd),
        })
      )
    ),
    el(
      'div',
      { className: 'cluster' },
      submitBtn,
      el(
        'a',
        {
          href: '/holidays',
          className: 'btn btn-secondary',
          onClick: (e) => {
            e.preventDefault();
            navigate('/holidays');
          },
        },
        'Back to holidays'
      ),
      !isNew
        ? el(
            'a',
            {
              href: '/roster',
              className: 'btn btn-ghost',
              onClick: (e) => {
                e.preventDefault();
                navigate('/roster');
              },
            },
            'Open Roster Periods'
          )
        : null
    ),
    el(
      'p',
      { className: 'muted' },
      isNew
        ? 'Create Holiday saves this holiday and automatically updates/re-publishes active non-closed roster periods.'
        : 'Save Changes saves holiday updates and refreshes active non-closed roster periods. Open Roster Periods lets you inspect versions or reconcile existing holidays.'
    )
  );

  host.append(header, policyAlert, form);

  const holidayDateInput = form.elements.namedItem('holidayDate');
  const weekdayText = el('p', { id: 'holiday-weekday', className: 'muted', 'aria-live': 'polite' },
    holidayDateInput?.value ? `Weekday: ${formatWeekday(holidayDateInput.value)}` : '');
  form.insertBefore(weekdayText, form.querySelector('.field-group') || form.firstChild);
  holidayDateInput?.addEventListener('change', () => {
    weekdayText.textContent = holidayDateInput.value
      ? `Weekday: ${formatWeekday(holidayDateInput.value)}`
      : 'Select a holiday date';
  }, { signal });

  let selectedEmployeesMap = new Map();
  if (isNew) {
    const modeSelect = form.elements.namedItem('assignmentMode');
    const teamSelect = form.elements.namedItem('assignmentTeamId');
    const manualContainer = form.querySelector('#manual-assignment-container');
    const employeeListEl = form.querySelector('#manual-employee-list');
    const selectedSummaryEl = form.querySelector('#manual-selected-employees');
    const employeeSelect = form.querySelector('#manualEmployeeIds');
    const employeeSearch = form.querySelector('#manual-employee-search');
    let allEmployeeOptions = [...employeeOptions];

    const syncHiddenSelectAndChips = () => {
      if (employeeSelect) {
        employeeSelect.replaceChildren(
          ...Array.from(selectedEmployeesMap.values()).map((opt) =>
            el('option', { value: opt.value, selected: true }, opt.label)
          )
        );
      }
      if (selectedSummaryEl) {
        if (selectedEmployeesMap.size === 0) {
          selectedSummaryEl.replaceChildren(
            el('span', { className: 'muted' }, 'No employees selected yet.')
          );
        } else {
          selectedSummaryEl.replaceChildren(
            el('strong', {}, `Selected (${selectedEmployeesMap.size}):`),
            ...Array.from(selectedEmployeesMap.values()).map((opt) =>
              el(
                'button',
                {
                  type: 'button',
                  className: 'btn btn-secondary btn-sm',
                  'aria-label': `Remove ${opt.label}`,
                  onClick: () => {
                    selectedEmployeesMap.delete(opt.value);
                    syncEmployeeOptions();
                  },
                },
                `${opt.label} ×`
              )
            )
          );
        }
      }
    };

    const syncEmployeeOptions = () => {
      const query = String(employeeSearch?.value || '').trim().toLowerCase();
      const mode = String(modeSelect?.value || 'SYSTEM');
      if (manualContainer) manualContainer.hidden = mode !== 'MANUAL';
      if (teamSelect?.closest('.field')) teamSelect.closest('.field').hidden = mode !== 'MANUAL';
      syncHiddenSelectAndChips();
      if (!employeeListEl) return;
      const filtered = allEmployeeOptions.filter((option) =>
        !query || option.label.toLowerCase().includes(query));
      if (!filtered.length) {
        employeeListEl.replaceChildren(el('span', { className: 'muted' }, 'No matching employees found.'));
        return;
      }
      employeeListEl.replaceChildren(
        ...filtered.map((option) => {
          const checked = selectedEmployeesMap.has(option.value);
          const checkbox = el('input', {
            type: 'checkbox',
            value: option.value,
            checked,
          });
          checkbox.addEventListener('change', () => {
            if (checkbox.checked) {
              selectedEmployeesMap.set(option.value, option);
            } else {
              selectedEmployeesMap.delete(option.value);
            }
            syncHiddenSelectAndChips();
          }, { signal });
          return el(
            'label',
            {
              className: 'cluster',
              style: 'cursor: pointer; padding: 4px 6px; border-radius: 4px;',
            },
            checkbox,
            el('span', {}, option.label)
          );
        })
      );
    };

    modeSelect?.addEventListener('change', syncEmployeeOptions, { signal });
    employeeSearch?.addEventListener('input', syncEmployeeOptions, { signal });
    teamSelect?.addEventListener('change', async () => {
      const teamId = teamSelect.value ? Number(teamSelect.value) : null;
      try {
        const result = teamId
          ? await employeesApi.listEmployees({ page: 0, pageSize: 100, active: true, teamId, signal })
          : await employeesApi.listEmployees({ page: 0, pageSize: 100, active: true, signal });
        allEmployeeOptions = (result?.items || [])
          .filter((employee) => isRotationEligibleOnDate(employee, holidayDateInput?.value || defaultHolidayDate))
          .map(toEmployeeOption);
        syncEmployeeOptions();
      } catch (err) {
        if (!isAbortError(err)) {
          clear(errorBox);
          errorBox.appendChild(createAlert({ variant: 'error', title: 'Unable to filter employees', message: err.message, correlationId: err.correlationId }));
        }
      }
    }, { signal });
    syncEmployeeOptions();
  }

  bindFormValidation(form, {
    signal,
    customValidators: {
      dutyWindowEnd: (val, f) => {
        const start = f.elements.namedItem('dutyWindowStart').value;
        if (!val || !start) return '';
        return val <= start ? 'Duty window end must be after start.' : '';
      },
    },
    onSubmitValid: async (fd) => {
      clearServerFieldErrors(form);
      clear(errorBox);
      const payload = {
        name: String(fd.get('name') || '').trim(),
        holidayDate: String(fd.get('holidayDate') || ''),
        category: String(fd.get('category') || '').trim() || null,
        description: String(fd.get('description') || '').trim() || null,
        primaryCount: Number(fd.get('primaryCount')),
        standbyCount: Number(fd.get('standbyCount')),
        dutyWindowStart: fromDateTimeLocalValue(fd.get('dutyWindowStart')),
        dutyWindowEnd: fromDateTimeLocalValue(fd.get('dutyWindowEnd')),
        assignmentMode: String(fd.get('assignmentMode') || 'SYSTEM'),
        // assignmentTeamId is a UI employee-list filter; omit it on MANUAL submit so cross-team selections are allowed
        assignmentTeamId: String(fd.get('assignmentMode') || 'SYSTEM') === 'MANUAL'
          ? null
          : (fd.get('assignmentTeamId') ? Number(fd.get('assignmentTeamId')) : null),
        manualEmployeeIds: selectedEmployeesMap.size > 0
          ? Array.from(selectedEmployeesMap.keys()).map((value) => Number(value)).filter(Number.isFinite)
          : fd.getAll('manualEmployeeIds').map((value) => Number(value)).filter(Number.isFinite),
      };

      submitBtn.disabled = true;
      submitBtn.textContent = 'Saving…';
      try {
        const saved = isNew
          ? await holidaysApi.createHoliday(payload)
          : await holidaysApi.updateHoliday(existing.id, payload, resolveIfMatch(existing));
        showToast(isNew ? 'Holiday created.' : 'Holiday updated.', { variant: 'success' });
        navigate(`/holidays/${saved.id}`);
      } catch (err) {
        applyServerFieldErrors(form, err.fieldErrors);
        errorBox.appendChild(
          createAlert({
            variant: 'error',
            title:
              err.status === 409
                ? 'Holiday cannot be directly edited (conflict or published reference)'
                : 'Holiday validation failed',
            message: err.message,
            correlationId: err.correlationId,
            actionLabel: err.status === 409 ? 'Reload' : '',
            onAction: err.status === 409 ? () => navigate(`/holidays/${existing.id}`) : null,
          })
        );
      } finally {
        submitBtn.disabled = false;
        submitBtn.textContent = isNew ? 'Create holiday' : 'Save pre-publication changes';
      }
    },
  });
}
