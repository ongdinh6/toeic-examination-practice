import { NavLink, Outlet } from 'react-router-dom'

export default function App() {
  return (
    <>
      <header className="topbar">
        <NavLink to="/" className="brand">
          Luyện TOEIC
        </NavLink>
        <nav>
          <NavLink to="/" end>
            Luyện đề
          </NavLink>
          <NavLink to="/library">Thư viện đề</NavLink>
        </nav>
      </header>
      <main>
        <Outlet />
      </main>
    </>
  )
}
