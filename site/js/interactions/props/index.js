// Tous les objets interactifs de la table (un fichier par objet).
import chestProp from './chest.js';
import diceProp from './dice.js';
import coinsProp from './coins.js';
import purseProp from './purse.js';
import candlesProp from './candles.js';
import lanternProp from './lantern.js';
import bookProp from './book.js';
import mapProp from './map.js';
import pawnsProp from './pawns.js';
import compassProp from './compass.js';
import mugProp from './mug.js';
import potionsProp from './potions.js';
import hourglassProp from './hourglass.js';
import daggerProp from './dagger.js';
import swordProp from './sword.js';
import shieldProp from './shield.js';
import letterProp from './letter.js';
import keyProp from './key.js';
import scrollsProp from './scrolls.js';
import mushroomsProp from './mushrooms.js';
import catProp from './cat.js';
import firefliesProp from './fireflies.js';
import tableProp from './table.js';
import portraitProp from './portrait.js';
import { hearthProp, windowProp } from './decor.js';

const FACTORIES = {
  chest: chestProp,
  dice: diceProp,
  coins: coinsProp,
  purse: purseProp,
  candles: candlesProp,
  lantern: lanternProp,
  book: bookProp,
  map: mapProp,
  pawns: pawnsProp,
  compass: compassProp,
  mug: mugProp,
  potions: potionsProp,
  hourglass: hourglassProp,
  dagger: daggerProp,
  sword: swordProp,
  shield: shieldProp,
  letter: letterProp,
  key: keyProp,
  scrolls: scrollsProp,
  mushrooms: mushroomsProp,
  cat: catProp,
  firefly: firefliesProp,
  table: tableProp,
  portrait: portraitProp,
  hearth: hearthProp,
  window: windowProp,
};

// Un objet qui plante à la création ne doit pas empêcher les autres de marcher.
export function createProps(ctx) {
  const out = {};
  for (const [name, make] of Object.entries(FACTORIES)) {
    try {
      out[name] = make(ctx);
    } catch (err) {
      console.error(`[interactions] ${name}`, err);
    }
  }
  return out;
}
