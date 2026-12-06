import {allocateFleetStock,certificateUnits} from './fleet-stock-selection';
describe('Fleet selection against verified stock',()=>{
  it('excludes six rows from ninety in RC order with zero first',()=>{
    const rows=Array.from({length:90},(_,i)=>({rc:i<3?0:i,vehicle_has_trailer:false}));
    const original=JSON.stringify(rows);
    const result=allocateFleetStock(rows,rows.map((_,i)=>i),84);
    expect([...result.excluded]).toEqual([0,1,2,3,4,5]);expect(result.selected.size).toBe(84);
    expect(result.requestedUnits).toBe(90);expect(result.selectedUnits).toBe(84);expect(JSON.stringify(rows)).toBe(original);
  });
  it('keeps all requested vehicles when stock is sufficient',()=>{
    const result=allocateFleetStock([{rc:0},{rc:100}],[0,1],2);
    expect(result.excluded.size).toBe(0);expect([...result.selected]).toEqual([0,1]);
  });
  it('counts a tractor and trailer as two and never splits the source row',()=>{
    const rows=[{rc:0,vehicle_has_trailer:true},{rc:100,vehicle_has_trailer:true}];
    const result=allocateFleetStock(rows,[0,1],3);
    expect(certificateUnits(rows[0])).toBe(2);expect([...result.excluded]).toEqual([0]);expect(result.selectedUnits).toBe(2);
    expect(rows[0].vehicle_has_trailer).toBeTrue();
  });
  it('excludes every requested row when verified stock is zero',()=>{
    expect(allocateFleetStock([{rc:0},{rc:100}],[0,1],0).selected.size).toBe(0);
  });
  it('only considers requested rows and uses original order to break ties',()=>{
    const rows=[{rc:0},{rc:5},{rc:5},{rc:10}];
    const result=allocateFleetStock(rows,[1,2,3],2);expect([...result.excluded]).toEqual([1]);
    expect(result.requestedUnits).toBe(3);expect(result.selected.has(0)).toBeFalse();
  });
  it('rejects an unverified or malformed capacity rather than treating it as zero',()=>{
    for(const count of [NaN,-1,1.5]) expect(()=>allocateFleetStock([{rc:100}],[0],count)).toThrow();
  });
});
