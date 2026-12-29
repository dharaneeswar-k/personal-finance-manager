package app.money.plan;

import java.util.OptionalLong;

/** Whoever knows what he still wants to put aside from this salary. Empty: there is no such plan now. */
public interface SetAside {
    OptionalLong stillToPutAside();
}
