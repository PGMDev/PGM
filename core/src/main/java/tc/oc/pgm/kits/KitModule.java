package tc.oc.pgm.kits;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.Iterables;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.logging.Logger;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.jdom2.Document;
import org.jdom2.Element;
import org.jspecify.annotations.Nullable;
import tc.oc.pgm.action.ActionModule;
import tc.oc.pgm.api.feature.FeatureDefinition;
import tc.oc.pgm.api.filter.Filter;
import tc.oc.pgm.api.map.MapModule;
import tc.oc.pgm.api.map.MapTag;
import tc.oc.pgm.api.map.factory.MapFactory;
import tc.oc.pgm.api.map.factory.MapModuleFactory;
import tc.oc.pgm.api.match.Match;
import tc.oc.pgm.api.match.MatchModule;
import tc.oc.pgm.filters.FilterMatchModule;
import tc.oc.pgm.filters.parse.DynamicFilterValidation;
import tc.oc.pgm.itemmeta.ItemModifyModule;
import tc.oc.pgm.shield.ShieldKit;
import tc.oc.pgm.teams.TeamMatchModule;
import tc.oc.pgm.teams.TeamModule;
import tc.oc.pgm.util.text.TextParser;
import tc.oc.pgm.util.xml.InvalidXMLException;
import tc.oc.pgm.util.xml.XMLUtils;

public class KitModule implements MapModule<KitMatchModule> {

  private static final MapTag TNT = new MapTag("tnt", "TNT");
  private final Set<KitRule> kitRules;
  private boolean hasTnt;
  private boolean hasShields;

  public KitModule(Set<KitRule> kitRules) {
    this.kitRules = ImmutableSet.copyOf(kitRules);
  }

  @Override
  public Collection<MapTag> getTags() {
    return hasTnt ? ImmutableList.of(TNT) : Collections.emptyList();
  }

  @Nullable
  @Override
  public Collection<Class<? extends MatchModule>> getHardDependencies() {
    return ImmutableList.of(FilterMatchModule.class);
  }

  @Override
  public KitMatchModule createMatchModule(Match match) {
    return new KitMatchModule(match, kitRules, hasShields);
  }

  @Override
  public Collection<Class<? extends MatchModule>> getWeakDependencies() {
    return ImmutableList.of(TeamMatchModule.class);
  }

  public static class Factory implements MapModuleFactory<KitModule> {

    @Override
    public Collection<Class<? extends MapModule<?>>> getWeakDependencies() {
      return ImmutableList.of(ActionModule.class, TeamModule.class, ItemModifyModule.class);
    }

    @Override
    public KitModule parse(MapFactory factory, Logger logger, Document doc)
        throws InvalidXMLException {
      Set<KitRule> kitRules = new HashSet<>();
      for (Element kitsElement : doc.getRootElement().getChildren("kits")) {
        for (Element kitElement : kitsElement.getChildren("kit")) {
          factory.getKits().parse(kitElement);
        }
        for (Element kitElement : XMLUtils.getChildren(kitsElement, "give", "take", "lend")) {
          KitRule kitRule = parseRule(factory, kitElement);
          kitRules.add(kitRule);
          factory.getFeatures().addFeature(kitElement, kitRule);
        }
      }

      return new KitModule(kitRules);
    }

    private KitRule parseRule(MapFactory factory, Element el) throws InvalidXMLException {
      KitRule.Action action = TextParser.parseEnum(el.getName(), KitRule.Action.class);
      Kit kit = factory.getKits().parseKitProperty(el, "kit");
      Filter filter =
          factory.getFilters().parseRequiredProperty(el, "filter", DynamicFilterValidation.PLAYER);

      return new KitRule(action, kit, filter);
    }
  }

  @Override
  public void postParse(MapFactory factory, Logger logger, Document doc)
      throws InvalidXMLException {
    for (Kit kit : factory.getKits().getKits()) {
      if (kit instanceof RemoveKit && !((RemoveKit) kit).getKit().isRemovable()) {
        throw new InvalidXMLException(
            "kit is not removable", factory.getFeatures().getNode((FeatureDefinition) kit));
      }

      if (kit instanceof ShieldKit) hasShields = true;

      if (kit instanceof ItemKit itKit) {
        for (ItemStack is : Iterables.concat(itKit.getSlotItems().values(), itKit.getFreeItems())) {
          if (!hasTnt && is.getType() == Material.TNT && is.getAmount() >= 16) {
            hasTnt = true;
          }
        }
      }
    }

    for (KitRule kitRule : this.kitRules) {
      if ((kitRule.getAction() == KitRule.Action.TAKE || kitRule.getAction() == KitRule.Action.LEND)
          && !kitRule.getKit().isRemovable()) {
        throw new InvalidXMLException(
            "kit is not removable", factory.getFeatures().getNode(kitRule));
      }
    }
  }
}
