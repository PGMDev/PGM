package tc.oc.pgm.modules;

import com.google.common.collect.ImmutableList;
import java.util.Collection;
import java.util.logging.Logger;
import org.jdom2.Document;
import org.jdom2.Element;
import tc.oc.pgm.api.filter.Filter;
import tc.oc.pgm.api.map.MapModule;
import tc.oc.pgm.api.map.factory.MapFactory;
import tc.oc.pgm.api.map.factory.MapModuleFactory;
import tc.oc.pgm.api.match.Match;
import tc.oc.pgm.filters.FilterModule;
import tc.oc.pgm.filters.matcher.StaticFilter;
import tc.oc.pgm.util.xml.InvalidXMLException;

public class MultiTradeModule implements MapModule<MultiTradeMatchModule> {

  private final Filter filter;

  public MultiTradeModule(Filter filter) {
    this.filter = filter;
  }

  @Override
  public MultiTradeMatchModule createMatchModule(Match match) {
    return new MultiTradeMatchModule(match, filter);
  }

  public static class Factory implements MapModuleFactory<MultiTradeModule> {
    @Override
    public Collection<Class<? extends MapModule<?>>> getSoftDependencies() {
      return ImmutableList.of(FilterModule.class);
    }

    @Override
    public MultiTradeModule parse(MapFactory factory, Logger logger, Document doc)
        throws InvalidXMLException {
      var parser = factory.getParser();
      Filter filter = StaticFilter.ALLOW;
      for (Element el : doc.getRootElement().getChildren("multitrade")) {
        filter = parser.filter(el, "filter").optional(filter);
      }
      return new MultiTradeModule(filter);
    }
  }
}
