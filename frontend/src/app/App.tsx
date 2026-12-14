import { AppBar, Box, Button, CssBaseline, List, ListItemButton, ListItemText, ThemeProvider, Toolbar, Typography, createTheme } from '@mui/material'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { BrowserRouter, Link, Navigate, Route, Routes, useLocation } from 'react-router-dom'
import { AuthProvider, useAuth } from '../features/auth/AuthContext'
import { LoginPage } from '../features/auth/LoginPage'
import { PASSWORD_FIELDS, routes } from './routes'
import { api } from '../shared/api/http'
import { FormButton } from '../shared/components/actions'

const theme = createTheme({ palette: { primary: { main: '#0f766e' }, background: { default: '#f8fafc' } } })
const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } })

export function App() {
  return (
    <ThemeProvider theme={theme}>
      <CssBaseline />
      <QueryClientProvider client={queryClient}>
        <AuthProvider>
          <BrowserRouter>
            <Shell />
          </BrowserRouter>
        </AuthProvider>
      </QueryClientProvider>
    </ThemeProvider>
  )
}

function Shell() {
  const { user, logout, hasRole } = useAuth()
  const { pathname } = useLocation()
  if (!user) return <LoginPage />

  const allowed = routes.filter((route) => !route.roles || hasRole(...route.roles))

  return (
    <>
      <AppBar position="static">
        <Toolbar sx={{ gap: 2 }}>
          <Typography variant="h6" sx={{ flexGrow: 1 }}>HealthVision AI</Typography>
          <Typography variant="body2">{user.fullName}</Typography>
          <Box sx={{ '& button': { color: 'inherit' } }}>
            <FormButton label="Password" variant="text" title="Change password" fields={PASSWORD_FIELDS}
              onSubmit={async (values) => {
                await api('/auth/change-password', 'POST', values)
                await logout()
              }} />
            <Button color="inherit" size="small" onClick={() => void logout()}>Sign out</Button>
          </Box>
        </Toolbar>
      </AppBar>
      <Box sx={{ display: 'flex', flexDirection: { xs: 'column', md: 'row' } }}>
        <List component="nav" sx={{ width: { md: 220 }, flexShrink: 0 }}>
          {allowed.filter((route) => !route.hidden).map((route) => (
            <ListItemButton key={route.path} component={Link} to={route.path} selected={pathname === route.path}>
              <ListItemText primary={route.label} />
            </ListItemButton>
          ))}
        </List>
        <Box component="main" sx={{ flexGrow: 1, p: 3, minWidth: 0 }}>
          <Routes>
            {allowed.map((route) => <Route key={route.path} path={route.path} element={route.element} />)}
            <Route path="*" element={<Navigate to={allowed[0]?.path ?? '/status'} replace />} />
          </Routes>
        </Box>
      </Box>
    </>
  )
}
