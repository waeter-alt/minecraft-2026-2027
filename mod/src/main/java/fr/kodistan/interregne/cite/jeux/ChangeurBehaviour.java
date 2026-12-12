package fr.kodistan.interregne.cite.jeux;

import fr.kodistan.interregne.cite.shop.ShopBehaviour;

/**
 * The croupier of the casino is its changer: the tables of Kirri's Casino take only tokens ({@link Jetons}), so he sells
 * them for Couronnes at par and buys them back the same way. His window is the usual shop window and his catalogue
 * (cite_shops/croupier.json) does all the work; nothing is made or lost. Kept as its own behaviour so the changer has a
 * place of his own should he ever need one.
 */
public final class ChangeurBehaviour implements ShopBehaviour
{
    public static final String VENDOR = "croupier";
}
