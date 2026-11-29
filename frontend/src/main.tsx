import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter, Route, Routes } from 'react-router-dom'
import './index.css'
import App from './App.tsx'
import { AuthProvider } from './auth.tsx'
import RequireLogin from './components/RequireLogin.tsx'
import ExamPage from './pages/ExamPage.tsx'
import Home from './pages/Home.tsx'
import Learners from './pages/Learners.tsx'
import Profile from './pages/Profile.tsx'
import Library from './pages/Library.tsx'
import ReviewTest from './pages/ReviewTest.tsx'

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <AuthProvider>
      <BrowserRouter>
        <Routes>
          <Route element={<App />}>
            <Route
              index
              element={
                <RequireLogin>
                  <Home />
                </RequireLogin>
              }
            />
            <Route
              path="exams/:id"
              element={
                <RequireLogin>
                  <ExamPage />
                </RequireLogin>
              }
            />
            <Route
              path="library"
              element={
                <RequireLogin admin>
                  <Library />
                </RequireLogin>
              }
            />
            <Route
              path="profile"
              element={
                <RequireLogin>
                  <Profile />
                </RequireLogin>
              }
            />
            <Route
              path="learners/:id?"
              element={
                <RequireLogin admin>
                  <Learners />
                </RequireLogin>
              }
            />
            <Route
              path="library/tests/:id"
              element={
                <RequireLogin admin>
                  <ReviewTest />
                </RequireLogin>
              }
            />
          </Route>
        </Routes>
      </BrowserRouter>
    </AuthProvider>
  </StrictMode>,
)
