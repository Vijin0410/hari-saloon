import { getDictText } from '@/shared/lib/dict';
import { useCallback, useEffect, useState, type ReactElement } from 'react';
import { zodResolver } from '@hookform/resolvers/zod';
import {
  ChevronDown,
  ChevronRight,
  Edit,
  Plus,
  Search,
  ShieldPlus,
  Trash2,
  ToggleLeft,
  ToggleRight,
} from 'lucide-react';
import { useForm } from 'react-hook-form';
import { menuApi, roleApi } from '@/shared/api/modules/systemApi';
import { Badge } from '@/shared/ui/Badge';
import { Button } from '@/shared/ui/Button';
import { ConfirmDialog } from '@/shared/ui/ConfirmDialog';
import { EmptyState } from '@/shared/ui/EmptyState';
import { Field } from '@/shared/ui/Field';
import { Input } from '@/shared/ui/Input';
import { Modal } from '@/shared/ui/Modal';
import { PageLoading } from '@/shared/ui/PageLoading';
import { Pagination } from '@/shared/ui/Pagination';
import { Select } from '@/shared/ui/Select';
import { Table, type TableColumn } from '@/shared/ui/Table';
import { Textarea } from '@/shared/ui/Textarea';
import { useDebounce } from '@/shared/hooks/useDebounce';
import { normalizeNumber } from '@/shared/lib/format';
import { useAuthStore } from '@/store/useAuthStore';
import { useTenantStoreFilter } from '@/features/system/model/useTenantStoreFilter';
import {
  collectMenuIds,
  getDataScopeLabel,
  getMenuTitle,
  getMenuTypeLabel,
  ROLE_MENU_TYPE_WEB,
} from '@/features/system/model/systemTypes';
import { roleFormSchema, type RoleFormValues } from '@/features/system/model/systemSchemas';
import type {
  EntityId,
  MenuVO,
  RolePageVO,
  StatusValue,
} from '@/features/system/model/systemTypes';
import type { RoleFormPayload } from '@/features/system/model/systemTypes';
import { DATA_SCOPE_OPTIONS, STATUS_OPTIONS } from '@/features/system/model/systemTypes';

/**
 * 角色管理面板，提供列表、增改删、启停和菜单权限分配。
 */
type RoleMode = 'create' | 'edit';

interface ConfirmState {
  title: string;
  description: string;
  ids: EntityId[];
}

function defaultRoleValues(): RoleFormValues {
  return {
    name: '',
    code: '',
    orderStaffType: 'NONE',
    sort: 0,
    status: 1,
    dataScope: 1,
    deptIds: '',
  };
}

function toRoleFormValues(payload: RoleFormPayload): RoleFormValues {
  return {
    id: payload.id,
    name: payload.name ?? '',
    code: payload.code ?? '',
    orderStaffType: payload.orderStaffType ?? 'NONE',
    sort: normalizeNumber(payload.sort, 0),
    status: normalizeNumber(payload.status, 1) as StatusValue,
    dataScope: normalizeNumber(payload.dataScope, 1) as RoleFormValues['dataScope'],
    deptIds: payload.deptIds ?? '',
  };
}

function toRolePayload(values: RoleFormValues): RoleFormPayload {
  return {
    id: values.id,
    name: values.name.trim(),
    code: values.code.trim(),
    orderStaffType: values.orderStaffType,
    sort: Number(values.sort),
    status: values.status,
    dataScope: values.dataScope,
    deptIds: values.deptIds?.trim() || null,
  };
}

function RoleFormDialog({
  mode,
  open,
  roleId,
  onClose,
  onSaved,
}: {
  mode: RoleMode;
  open: boolean;
  roleId: EntityId | null;
  onClose: () => void;
  onSaved: () => void;
}) {
  const [loadingForm, setLoadingForm] = useState(false);
  const [submitLoading, setSubmitLoading] = useState(false);
  const [isPreset, setIsPreset] = useState(false);
  const {
    formState: { errors },
    handleSubmit,
    register,
    reset,
    watch,
  } = useForm<RoleFormValues>({
    resolver: zodResolver(roleFormSchema),
    defaultValues: defaultRoleValues(),
  });
  const dataScope = watch('dataScope');

  useEffect(() => {
    if (!open) {
      return;
    }

    if (mode === 'create') {
      reset(defaultRoleValues());
      setIsPreset(false);
      return;
    }

    if (!roleId) {
      return;
    }

    let active = true;
    setLoadingForm(true);
    roleApi
      .getForm(roleId)
      .then((payload) => {
        if (active) {
          reset(toRoleFormValues(payload));
          setIsPreset(Boolean(payload.preset));
        }
      })
      .finally(() => {
        if (active) {
          setLoadingForm(false);
        }
      });

    return () => {
      active = false;
    };
  }, [mode, open, reset, roleId]);

  async function handleSave(values: RoleFormValues): Promise<void> {
    setSubmitLoading(true);
    try {
      const payload = toRolePayload(values);
      if (mode === 'create') {
        await roleApi.create(payload);
      } else if (payload.id) {
        await roleApi.update(payload.id, payload);
      }
      onSaved();
      onClose();
    } finally {
      setSubmitLoading(false);
    }
  }

  return (
    <Modal
      description="角色用于控制用户能看到哪些页面和按钮。"
      footer={
        <>
          <Button onClick={onClose} variant="secondary">
            取消
          </Button>
          <Button loading={submitLoading} onClick={handleSubmit(handleSave)}>
            保存
          </Button>
        </>
      }
      onClose={onClose}
      open={open}
      title={mode === 'create' ? '新增角色' : '编辑角色'}
    >
      {loadingForm ? (
        <PageLoading />
      ) : (
        <form className="space-y-4" onSubmit={handleSubmit(handleSave)}>
          <div className="grid gap-4 md:grid-cols-2">
            <Field error={errors.name?.message} label="角色名称" required>
              <Input
                invalid={Boolean(errors.name)}
                placeholder="例如：门店管理员"
                {...register('name')}
              />
            </Field>
            <Field error={errors.code?.message} label="角色编码" required>
              <>
                <Input
                  disabled={isPreset}
                  invalid={Boolean(errors.code)}
                  placeholder="例如：STORE_ADMIN"
                  {...register('code')}
                />
                {isPreset ? (
                  <span className="text-xs text-zinc-500 dark:text-zinc-400">
                    系统预置角色编码不可修改。
                  </span>
                ) : null}
              </>
            </Field>
            <Field error={errors.sort?.message} label="排序" required>
              <Input
                invalid={Boolean(errors.sort)}
                type="number"
                {...register('sort', { valueAsNumber: true })}
              />
            </Field>
            <Field error={errors.status?.message} label="状态" required>
              <Select
                invalid={Boolean(errors.status)}
                {...register('status', { valueAsNumber: true })}
              >
                {STATUS_OPTIONS.map((item) => (
                  <option key={item.value} value={item.value}>
                    {item.label}
                  </option>
                ))}
              </Select>
            </Field>
          </div>

          <Field
            error={errors.orderStaffType?.message}
            label="开单默认身份"
            required
            hint="当前登录用户默认作为服务人员，明确设为助理时带入助理栏。"
          >
            <Select invalid={Boolean(errors.orderStaffType)} {...register('orderStaffType')}>
              <option value="NONE">默认服务人员</option>
              <option value="STAFF">服务人员</option>
              <option value="ASSISTANT">助理</option>
            </Select>
          </Field>
          <Field error={errors.dataScope?.message} label="数据范围" required>
            <Select
              invalid={Boolean(errors.dataScope)}
              {...register('dataScope', { valueAsNumber: true })}
            >
              {DATA_SCOPE_OPTIONS.map((item) => (
                <option key={item.value} value={item.value}>
                  {item.label}
                </option>
              ))}
            </Select>
          </Field>

          {dataScope === 5 ? (
            <Field error={errors.deptIds?.message} label="自定义部门ID" required>
              <Textarea
                invalid={Boolean(errors.deptIds)}
                placeholder="多个部门 ID 用英文逗号分隔"
                {...register('deptIds')}
              />
            </Field>
          ) : (
            <Field label="自定义部门ID">
              <Textarea readOnly value="仅在数据范围选择「自定义部门」时启用。" />
            </Field>
          )}
          <button className="hidden" type="submit" />
        </form>
      )}
    </Modal>
  );
}

function MenuPermissionDialog({
  open,
  roleId,
  onClose,
  onSaved,
}: {
  open: boolean;
  roleId: EntityId | null;
  onClose: () => void;
  onSaved: () => void;
}) {
  const [menuTree, setMenuTree] = useState<MenuVO[]>([]);
  const [selectedIds, setSelectedIds] = useState<EntityId[]>([]);
  const [loading, setLoading] = useState(false);
  const [submitLoading, setSubmitLoading] = useState(false);
  const [queryKeyword, setQueryKeyword] = useState('');
  const [queryPath, setQueryPath] = useState('');
  const [queryPerm, setQueryPerm] = useState('');
  const [collapsedIds, setCollapsedIds] = useState<Set<string>>(new Set());

  useEffect(() => {
    if (!open || !roleId) {
      return;
    }

    let active = true;
    setLoading(true);
    Promise.all([menuApi.list(), roleApi.menuIds(roleId, ROLE_MENU_TYPE_WEB)])
      .then(([menus, menuIds]) => {
        if (active) {
          setMenuTree(menus);
          setSelectedIds(menuIds);
          setCollapsedIds(new Set());
        }
      })
      .finally(() => {
        if (active) {
          setLoading(false);
        }
      });

    return () => {
      active = false;
    };
  }, [open, roleId]);

  function loadMenuTree(): void {
    setLoading(true);
    menuApi
      .list({
        title: queryKeyword.trim() || undefined,
        path: queryPath.trim() || undefined,
        perm: queryPerm.trim() || undefined,
      })
      .then((menus) => {
        setMenuTree(menus);
        setCollapsedIds(new Set());
      })
      .finally(() => {
        setLoading(false);
      });
  }

  function updateSelection(menu: MenuVO, checked: boolean): void {
    const menuIds = collectMenuIds([menu]);
    setSelectedIds((current) => {
      const next = checked
        ? Array.from(new Set([...current, ...menuIds]))
        : current.filter((id) => !menuIds.includes(id));
      return next;
    });
  }

  function toggleCollapse(id: string): void {
    setCollapsedIds((prev) => {
      const next = new Set(prev);
      if (next.has(id)) {
        next.delete(id);
      } else {
        next.add(id);
      }
      return next;
    });
  }

  function renderMenuNodes(nodes: MenuVO[], depth = 0): ReactElement[] {
    return nodes.flatMap((node) => {
      const id = String(node.id);
      const checked = selectedIds.includes(node.id);
      const children = node.children ?? [];
      const hasChildren = children.length > 0;
      const collapsed = collapsedIds.has(id);
      return [
        <div className="space-y-1.5" key={`menu-node-${node.id}`}>
          <div
            className={
              depth === 0
                ? 'flex items-start gap-2 rounded-md border border-salon-line bg-slate-50 px-3 py-2.5 text-sm dark:border-zinc-800 dark:bg-zinc-900/50'
                : 'flex items-start gap-2 rounded-md border border-salon-line bg-white px-3 py-2 text-sm dark:border-zinc-800 dark:bg-zinc-950'
            }
          >
            <div className="flex items-center gap-1">
              {hasChildren ? (
                <button
                  className="rounded p-0.5 border border-zinc-300 hover:border-zinc-400 dark:border-zinc-600 dark:hover:border-zinc-500 text-zinc-400 transition hover:text-salon-accent"
                  onClick={() => toggleCollapse(id)}
                  type="button"
                >
                  {collapsed ? (
                    <ChevronRight className="size-4" />
                  ) : (
                    <ChevronDown className="size-4" />
                  )}
                </button>
              ) : (
                <span className="inline-block w-4" />
              )}
              <input
                checked={checked}
                className="mt-0.5 size-4 rounded border-salon-line text-salon-accent focus:ring-salon-accent"
                onChange={(event) => updateSelection(node, event.target.checked)}
                type="checkbox"
              />
            </div>
            <div className="min-w-0">
              <div className="flex flex-wrap items-center gap-2">
                <span
                  className={
                    depth === 0
                      ? 'font-semibold text-salon-ink dark:text-zinc-100'
                      : 'font-medium text-salon-ink dark:text-zinc-100'
                  }
                >
                  {getMenuTitle(node)}
                </span>
                <Badge tone="info">{getMenuTypeLabel(node.type)}</Badge>
              </div>
              <div className="mt-1 text-xs text-zinc-500 dark:text-zinc-400">
                {node.perm || node.path || '未配置权限标识'}
              </div>
            </div>
          </div>
          {hasChildren && !collapsed ? (
            <div className="ml-5 space-y-1.5 border-l-2 border-salon-line pl-3 dark:border-zinc-700">
              {renderMenuNodes(children, depth + 1)}
            </div>
          ) : null}
        </div>,
      ];
    });
  }

  async function handleSave(): Promise<void> {
    if (!roleId) {
      return;
    }
    setSubmitLoading(true);
    try {
      await roleApi.updateMenus(roleId, ROLE_MENU_TYPE_WEB, selectedIds);
      onSaved();
      onClose();
    } finally {
      setSubmitLoading(false);
    }
  }

  return (
    <Modal
      description="勾选页面和按钮节点后保存即可完成权限分配。"
      footer={
        <>
          <Button onClick={onClose} variant="secondary">
            取消
          </Button>
          <Button loading={submitLoading} onClick={handleSave}>
            保存权限
          </Button>
        </>
      }
      maxWidthClassName="max-w-3xl"
      onClose={onClose}
      open={open}
      title="菜单权限分配"
    >
      {loading ? (
        <PageLoading />
      ) : menuTree.length ? (
        <div className="space-y-3">
          <div className="grid gap-2 md:grid-cols-[1fr_1fr_1fr_auto]">
            <Input
              onChange={(event) => setQueryKeyword(event.target.value)}
              onKeyDown={(event) => {
                if (event.key === 'Enter') {
                  loadMenuTree();
                }
              }}
              clearable
              placeholder="菜单名称"
              value={queryKeyword}
            />
            <Input
              onChange={(event) => setQueryPath(event.target.value)}
              onKeyDown={(event) => {
                if (event.key === 'Enter') {
                  loadMenuTree();
                }
              }}
              clearable
              placeholder="路由路径"
              value={queryPath}
            />
            <Input
              onChange={(event) => setQueryPerm(event.target.value)}
              onKeyDown={(event) => {
                if (event.key === 'Enter') {
                  loadMenuTree();
                }
              }}
              clearable
              placeholder="权限编码"
              value={queryPerm}
            />
            <Button icon={<Search className="size-4" />} onClick={loadMenuTree} variant="secondary">
              查询
            </Button>
          </div>
          <div className="max-h-[60vh] space-y-2 overflow-y-auto">{renderMenuNodes(menuTree)}</div>
        </div>
      ) : (
        <EmptyState description="菜单树为空。" title="暂无菜单" />
      )}
    </Modal>
  );
}

export function RoleManagement() {
  const hasPermission = useAuthStore((state) => state.hasPermission);
  const { showTenant, tenantId, tenantOptions, changeTenant, isRoot } = useTenantStoreFilter();
  const [rows, setRows] = useState<RolePageVO[]>([]);
  const [loading, setLoading] = useState(false);
  const [submitLoading, setSubmitLoading] = useState(false);
  const [confirm, setConfirm] = useState<ConfirmState | null>(null);
  const [modalMode, setModalMode] = useState<RoleMode | null>(null);
  const [activeRoleId, setActiveRoleId] = useState<EntityId | null>(null);
  const [menuRoleId, setMenuRoleId] = useState<EntityId | null>(null);
  const [selectedIds, setSelectedIds] = useState<EntityId[]>([]);
  const [total, setTotal] = useState(0);
  const [pageNum, setPageNum] = useState(1);
  const [pageSize] = useState(10);
  const [queryKeyword, setQueryKeyword] = useState('');
  const debouncedKeyword = useDebounce(queryKeyword, 350);

  const selectedCount = selectedIds.length;

  const loadRoles = useCallback(async (): Promise<void> => {
    setLoading(true);
    try {
      const page = await roleApi.list({
        pageNum,
        pageSize,
        keywords: debouncedKeyword.trim() || undefined,
        tenantId: isRoot ? tenantId || undefined : undefined,
      });
      setRows(page.list);
      setTotal(page.total);
      setSelectedIds([]);
    } finally {
      setLoading(false);
    }
  }, [debouncedKeyword, pageNum, pageSize, isRoot, tenantId]);

  useEffect(() => {
    void loadRoles();
  }, [loadRoles]);

  function openCreate(): void {
    setModalMode('create');
    setActiveRoleId(null);
  }

  function openEdit(roleId: EntityId): void {
    setModalMode('edit');
    setActiveRoleId(roleId);
  }

  function closeForm(): void {
    setModalMode(null);
    setActiveRoleId(null);
  }

  function openPermission(roleId: EntityId): void {
    setMenuRoleId(roleId);
  }

  function closePermission(): void {
    setMenuRoleId(null);
  }

  function toggleSelection(roleId: EntityId): void {
    setSelectedIds((current) =>
      current.includes(roleId) ? current.filter((item) => item !== roleId) : [...current, roleId],
    );
  }

  function toggleSelectAll(checked: boolean): void {
    setSelectedIds(checked ? rows.map((row) => row.id) : []);
  }

  async function handleDelete(ids: EntityId[]): Promise<void> {
    if (!ids.length) {
      return;
    }
    setSubmitLoading(true);
    try {
      await roleApi.remove(ids);
      await loadRoles();
    } finally {
      setSubmitLoading(false);
      setConfirm(null);
    }
  }

  async function toggleStatus(row: RolePageVO): Promise<void> {
    await roleApi.updateStatus(row.id, row.status === 1 ? 0 : 1);
    await loadRoles();
  }

  const columns: TableColumn<RolePageVO>[] = [
    {
      title: (
        <input
          checked={rows.length > 0 && rows.every((r) => selectedIds.includes(r.id))}
          className="size-4 rounded border-salon-line text-salon-accent focus:ring-salon-accent"
          onChange={(e) => toggleSelectAll(e.target.checked)}
          type="checkbox"
        />
      ),
      width: '40px',
      render: (row) => (
        <input
          checked={selectedIds.includes(row.id)}
          className="size-4 rounded border-salon-line text-salon-accent focus:ring-salon-accent"
          onChange={() => toggleSelection(row.id)}
          type="checkbox"
        />
      ),
    },
    {
      title: '角色名称',
      render: (r) => <span className="font-medium text-salon-ink dark:text-white">{r.name}</span>,
    },
    { title: '编码', render: (r) => r.code },
    { title: '开单默认身份', render: (r) => r.orderStaffType === 'STAFF' ? '服务人员' : r.orderStaffType === 'ASSISTANT' ? '助理' : '默认服务人员' },
    { title: '排序', render: (r) => r.sort ?? 0 },
    {
      title: '数据范围',
      render: (r) => <Badge tone="info">{getDataScopeLabel(r.dataScope)}</Badge>,
    },
    {
      title: '状态',
      render: (r) => (
        <Badge tone={r.status === 1 ? 'success' : 'danger'}>{getDictText(r.status_text)}</Badge>
      ),
    },
    {
      title: '操作',
      align: 'right',
      render: (r) => (
        <div className="flex justify-end gap-2">
          {hasPermission('system:role:status') ? (
            <Button
              icon={
                r.status === 1 ? (
                  <ToggleLeft className="size-4" />
                ) : (
                  <ToggleRight className="size-4" />
                )
              }
              onClick={() => void toggleStatus(r)}
              size="sm"
              variant="secondary"
            >
              {r.status === 1 ? '禁用' : '启用'}
            </Button>
          ) : null}
          {hasPermission('system:role:edit') ? (
            <Button
              icon={<Edit className="size-4" />}
              onClick={() => openEdit(r.id)}
              size="sm"
              variant="secondary"
            >
              编辑
            </Button>
          ) : null}
          {hasPermission('system:role:assign') ? (
            <Button
              icon={<ShieldPlus className="size-4" />}
              onClick={() => openPermission(r.id)}
              size="sm"
              variant="soft"
            >
              权限分配
            </Button>
          ) : null}
          {hasPermission('system:role:delete') ? (
            <Button
              icon={<Trash2 className="size-4" />}
              onClick={() =>
                setConfirm({
                  title: '删除角色',
                  description: `确定删除角色「${r.name}」吗？`,
                  ids: [r.id],
                })
              }
              size="sm"
              variant="danger"
            >
              删除
            </Button>
          ) : null}
        </div>
      ),
    },
  ];

  return (
    <section className="space-y-4">
      <div className="flex flex-col gap-3 rounded-lg border border-salon-line bg-white p-4 shadow-sm dark:border-zinc-800 dark:bg-zinc-950 lg:flex-row lg:items-center lg:justify-between">
        <div>
          <h1 className="text-lg font-semibold">角色管理</h1>
          <p className="mt-1 text-sm text-zinc-500 dark:text-zinc-400">
            管理角色、数据范围和菜单权限。
          </p>
        </div>
        <div className="flex flex-wrap gap-2">
          {hasPermission('system:role:add') ? (
            <Button icon={<Plus className="size-4" />} onClick={openCreate}>
              新增角色
            </Button>
          ) : null}
          {hasPermission('system:role:delete') ? (
            <Button
              disabled={selectedCount === 0}
              icon={<Trash2 className="size-4" />}
              onClick={() =>
                setConfirm({
                  title: '批量删除角色',
                  description: `确定删除已选中的 ${selectedCount} 个角色吗？`,
                  ids: selectedIds,
                })
              }
              variant="danger"
            >
              删除所选
            </Button>
          ) : null}
        </div>
      </div>

      <div className="rounded-lg border border-salon-line bg-white p-4 shadow-sm dark:border-zinc-800 dark:bg-zinc-950">
        <div className="flex flex-wrap items-center gap-3">
          <div className="relative min-w-[200px] flex-1">
            <Search className="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-zinc-400" />
            <Input
              className="pl-9"
              clearable
              placeholder="按角色名称或编码搜索"
              value={queryKeyword}
              onChange={(event) => setQueryKeyword(event.target.value)}
            />
          </div>
          {showTenant ? (
            <Select
              className="md:w-44"
              value={tenantId}
              onChange={(event) => changeTenant(event.target.value)}
            >
              <option value="">全部租户</option>
              {tenantOptions.map((item) => (
                <option key={item.value} value={item.value}>
                  {item.label}
                </option>
              ))}
            </Select>
          ) : null}
          <Button
            className="lg:w-24"
            icon={<Search className="size-4" />}
            onClick={loadRoles}
            variant="secondary"
          >
            查询
          </Button>
        </div>
      </div>

      <Table
        columns={columns}
        data={rows}
        rowKey={(r) => r.id}
        loading={loading}
        empty={<EmptyState description="没有匹配的角色。" title="暂无角色数据" />}
      />

      <Pagination pageNum={pageNum} pageSize={pageSize} total={total} onChange={setPageNum} />

      {modalMode ? (
        <RoleFormDialog
          mode={modalMode}
          onClose={closeForm}
          onSaved={loadRoles}
          open={Boolean(modalMode)}
          roleId={activeRoleId}
        />
      ) : null}

      <MenuPermissionDialog
        onClose={closePermission}
        onSaved={loadRoles}
        open={Boolean(menuRoleId)}
        roleId={menuRoleId}
      />

      <ConfirmDialog
        confirmLabel="删除"
        danger
        description={confirm ? confirm.description : ''}
        loading={submitLoading}
        onCancel={() => setConfirm(null)}
        onConfirm={() => void handleDelete(confirm?.ids ?? [])}
        open={Boolean(confirm)}
        title={confirm ? confirm.title : '删除角色'}
      />
    </section>
  );
}
