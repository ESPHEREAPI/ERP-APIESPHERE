export interface StockVehicle { rc?:unknown; vehicle_has_trailer?:boolean; }
export function certificateUnits(vehicle:StockVehicle):number {return vehicle.vehicle_has_trailer?2:1;}

/** Keeps source rows intact: only the submitted selection is reduced. Tractor/trailer rows are atomic. */
export function allocateFleetStock(vehicles:readonly StockVehicle[],requested:Iterable<number>,available:number):{
  selected:Set<number>;excluded:Set<number>;requestedUnits:number;selectedUnits:number;
} {
  if(!Number.isInteger(available) || available<0) throw new RangeError('Unverified stock capacity');
  const indices=Array.from(new Set(requested)).sort((a,b)=>a-b);
  if(indices.some(index=>!Number.isInteger(index) || !vehicles[index])) throw new RangeError('Unknown vehicle');
  const selected=new Set(indices),excluded=new Set<number>();
  let selectedUnits=indices.reduce((sum,index)=>sum+certificateUnits(vehicles[index]),0);
  const requestedUnits=selectedUnits;
  const priority=(index:number):number=>{
    const raw=vehicles[index].rc;
    if(raw===null || raw===undefined || raw==='') return Number.POSITIVE_INFINITY;
    const value=Number(raw);
    return Number.isFinite(value) && value>=0?value:Number.POSITIVE_INFINITY;
  };
  const order=[...indices].sort((a,b)=>(priority(a)-priority(b)) || a-b);
  for(const index of order) {
    if(selectedUnits<=available) break;
    selected.delete(index);excluded.add(index);selectedUnits-=certificateUnits(vehicles[index]);
  }
  return {selected,excluded,requestedUnits,selectedUnits};
}
