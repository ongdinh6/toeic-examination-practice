import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter, Route, Routes } from 'react-router-dom'
import './index.css'
import App from './App.tsx'
import Home from './pages/Home.tsx'
import ExamPage from './pages/ExamPage.tsx'
import Library from './pages/Library.tsx'
import ReviewTest from './pages/ReviewTest.tsx'

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <BrowserRouter>
      <Routes>
        <Route element={<App />}>
          <Route index element={<Home />} />
          <Route path="exams/:id" element={<ExamPage />} />
          <Route path="library" element={<Library />} />
          <Route path="library/tests/:id" element={<ReviewTest />} />
        </Route>
      </Routes>
    </BrowserRouter>
  </StrictMode>,
)
