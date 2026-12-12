// Coffre (interaction 1) : clic = ouverture (chronologie du moteur). La curiosité est comptée
// à chaque ouverture, quel que soit le chemin (bouton, clic, clé, clavier).
export default function chestProp({ openChest }) {
  return {
    ids: ['chest'],
    curiosity: 'chest',
    manualDiscover: true,
    click() {
      openChest();
    },
  };
}
