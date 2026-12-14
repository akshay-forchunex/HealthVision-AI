import { Chip, Stack } from '@mui/material'
import { api, type User } from '../../shared/api/http'
import { FormButton } from '../../shared/components/actions'
import type { Field } from '../../shared/components/FormDialog'
import { PageHeader } from '../../shared/components/PageHeader'
import { ResourceTable } from '../../shared/components/ResourceTable'
import { options, ROLES } from '../../shared/options'

const roleField: Field = { name: 'roles', label: 'Roles', type: 'multiselect', options: options(ROLES), required: true }
const nameField: Field = { name: 'fullName', label: 'Full name', required: true }

export function UsersPage() {
  return (
    <>
      <PageHeader title="Users">
        <FormButton label="New user" title="New user"
          fields={[
            { name: 'email', label: 'Email', type: 'email', required: true },
            nameField,
            { name: 'password', label: 'Password (12+ characters)', type: 'password', required: true },
            roleField,
          ]}
          onSubmit={(values) => api('/users', 'POST', values)} />
      </PageHeader>
      <ResourceTable<User> path="/users" columns={[
        { header: 'Name', render: (u) => u.fullName },
        { header: 'Email', render: (u) => u.email },
        { header: 'Roles', render: (u) => <Stack direction="row" spacing={0.5}>{u.roles.map((r) => <Chip key={r} size="small" label={r} />)}</Stack> },
        { header: 'Status', render: (u) => (u.enabled ? 'Active' : 'Disabled') },
        { header: '', render: (u) => (
          <Stack direction="row" spacing={1}>
            <FormButton label="Edit" variant="text" title="Edit user" initial={u}
              fields={[nameField, roleField, { name: 'enabled', label: 'Account is active', type: 'checkbox' }]}
              onSubmit={(values) => api(`/users/${u.id}`, 'PATCH', values)} />
            <FormButton label="Reset password" variant="text" title={`Reset password for ${u.fullName}`}
              fields={[{ name: 'newPassword', label: 'New password (12+ characters)', type: 'password', required: true }]}
              onSubmit={(values) => api(`/users/${u.id}/password`, 'POST', values)} />
          </Stack>
        ) },
      ]} />
    </>
  )
}
