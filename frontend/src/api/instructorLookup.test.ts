import {afterEach,expect,it,vi} from 'vitest';
import {SisApi,ApiProblem} from './sis';
afterEach(()=>vi.restoreAllMocks());
it('preserves existing ADMIN lookup route and identity-only projection',async()=>{
 const fetcher=vi.fn<typeof fetch>(async()=>new Response('[{"id":7,"accountId":999,"name":"must not project"}]',{status:200}));
 const rows=await new SisApi({token:'dummy',fetcher}).instructors();
 expect(rows).toEqual([{id:7}]);expect(fetcher.mock.calls[0][0]).toBe('/api/v1/instructors');
});
it.each([401,403])('does not reinterpret %s as an empty instructor directory',async status=>{
 const fetcher=vi.fn<typeof fetch>(async()=>new Response('{}',{status}));await expect(new SisApi({token:'dummy',fetcher}).instructors()).rejects.toBeInstanceOf(ApiProblem);
});
it('rejects malformed reference identifiers',async()=>{
 const fetcher=vi.fn<typeof fetch>(async()=>new Response('[{"id":-1}]',{status:200}));await expect(new SisApi({token:'dummy',fetcher}).instructors()).rejects.toBeInstanceOf(ApiProblem);
});
