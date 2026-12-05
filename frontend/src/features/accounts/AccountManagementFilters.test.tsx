import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { afterEach, expect, test, vi } from 'vitest'
import { adminApi } from '../../api/adminApi'
import { AuthContext } from '../../auth/auth-state'
import { AccountManagementPage } from './AccountManagementPage'
vi.mock('../../api/adminApi',()=>({adminApi:{staff:vi.fn(),provision:vi.fn(),roles:vi.fn(),enabled:vi.fn(),resetPassword:vi.fn()}}))
const session={user:{id:'a',email:'admin@synthetic.test',roles:['ADMIN'],mustChangePassword:false},accessToken:'token',loading:false,login:async()=>undefined,logout:async()=>undefined,completePasswordChange:async()=>undefined}; const page={content:[],page:0,size:20,totalElements:0,totalPages:0};
afterEach(()=>{cleanup();vi.resetAllMocks()})
test('sends combined account filters to the server and clears them',async()=>{vi.mocked(adminApi.staff).mockResolvedValue(page);render(<AuthContext.Provider value={session}><AccountManagementPage/></AuthContext.Provider>);await screen.findByText('No staff records available.');fireEvent.change(screen.getByLabelText('Search accounts'),{target:{value:'perera'}});fireEvent.change(screen.getByLabelText('Role'),{target:{value:'DOCTOR'}});fireEvent.change(screen.getByLabelText('Account status'),{target:{value:'DISABLED'}});await waitFor(()=>expect(String(vi.mocked(adminApi.staff).mock.calls.at(-1)?.[1])).toContain('q=perera'));const query=String(vi.mocked(adminApi.staff).mock.calls.at(-1)?.[1]);expect(query).toContain('role=DOCTOR');expect(query).toContain('accountStatus=DISABLED');fireEvent.click(screen.getByRole('button',{name:'Clear filters'}));await waitFor(()=>expect(String(vi.mocked(adminApi.staff).mock.calls.at(-1)?.[1])).not.toContain('accountStatus='))})
