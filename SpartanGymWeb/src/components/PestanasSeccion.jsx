import { NavLink } from 'react-router-dom';

const PestanasSeccion = ({ tabs, ariaLabel }) => (
  <nav
    aria-label={ariaLabel}
    className="mb-5 flex max-w-full gap-1 overflow-x-auto rounded-xl border border-white/10 bg-[#0d0d0d] p-1"
  >
    {tabs.map((tab) => (
      <NavLink
        key={tab.to}
        to={tab.to}
        end
        className={({ isActive }) =>
          `min-h-11 shrink-0 whitespace-nowrap rounded-lg px-4 py-2.5 text-sm font-bold transition-colors ${
            isActive
              ? 'bg-red-600 text-white'
              : 'text-gray-400 hover:bg-white/5 hover:text-white'
          }`
        }
      >
        {tab.label}
      </NavLink>
    ))}
  </nav>
);

export default PestanasSeccion;
