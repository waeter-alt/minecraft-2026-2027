// Table (interaction 26) : un « toc » sur le bois nu, un peu de poussière se soulève.
export default function tableProp({ engine, audio, kit }) {
  return {
    ids: ['table'],
    curiosity: null,
    click(hit) {
      const p = hit.point ? hit.point.clone() : kit.world('table');
      if (!p) return;
      p.y = Math.max(p.y, 0.05);
      audio.play('knock');
      engine.fx.emit('smoke', p, 8, { color: ['#c9a46a', '#8a5a2b'], spread: { x: 0.35, y: 0.02, z: 0.35 }, up: 0.35, speed: 0.4, life: 1.2, size: 0.5 });
      engine.fx.emit('sparks', p, 6, { color: ['#ffd9a0'], speed: 0.6, up: 0.6, life: 0.6, size: 0.06 });
    },
  };
}
