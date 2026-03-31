import org.springframework.boot.*;
import org.springframework.boot.autoconfigure.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.http.*;
import javax.xml.bind.*;
import javax.xml.validation.*;
import java.io.*;
import java.math.*;
import java.time.*;
import java.util.*;
import javax.persistence.*;
import org.apache.commons.lang3.exception.*;

@SpringBootApplication
public class InvoiceProcessorApp {
    public static void main(String[] args) {
        SpringApplication.run(InvoiceProcessorApp.class, args);
    }
}

@RestController
@RequestMapping("/invoices")
class InvoiceController {
    private final InvoiceService service;

    public InvoiceController(InvoiceService service) {
        this.service = service;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<InvoiceSummary> processInvoice(@RequestParam("file") MultipartFile file) {
        try {
            return ResponseEntity.ok(service.processInvoice(file.getInputStream()));
        } catch (Exception e) {
            throw new InvoiceProcessingException("Processing failed: " + ExceptionUtils.getRootCauseMessage(e));
        }
    }
}

@Service
class InvoiceService {
    private final Schema schema;
    private final JAXBContext jaxbContext;
    private final TaxCalculator taxCalculator;
    private final InvoiceRepository invoiceRepo;
    private final SummaryRepository summaryRepo;

    public InvoiceService(InvoiceRepository ir, SummaryRepository sr) throws Exception {
        this.invoiceRepo = ir;
        this.summaryRepo = sr;
        this.schema = SchemaFactory.newInstance("http://www.w3.org/2001/XMLSchema")
            .newSchema(getClass().getResource("/invoice.xsd"));
        this.jaxbContext = JAXBContext.newInstance(XmlInvoice.class);
        this.taxCalculator = new VatTaxCalculator(new BigDecimal("0.20"));
    }

    public InvoiceSummary processInvoice(InputStream xmlStream) throws Exception {
        XmlInvoice xmlInvoice = validateAndParse(xmlStream);
        InvoiceEntity entity = mapToEntity(xmlInvoice);
        InvoiceEntity saved = invoiceRepo.save(entity);
        
        BigDecimal total = calculateTotal(xmlInvoice.getItems());
        BigDecimal tax = taxCalculator.calculateTax(total);
        
        return summaryRepo.save(new InvoiceSummary(
            null, saved.getId(), total, tax, LocalDateTime.now()
        ));
    }

    private XmlInvoice validateAndParse(InputStream xml) throws Exception {
        Validator validator = schema.newValidator();
        validator.validate(new StreamSource(xml));
        xml.reset();
        return (XmlInvoice) jaxbContext.createUnmarshaller().unmarshal(xml);
    }

    private InvoiceEntity mapToEntity(XmlInvoice xml) {
        return new InvoiceEntity(null, xml.getCustomer(), xml.getDate(), 
            xml.getItems().stream()
                .map(i -> new LineItem(i.getDescription(), i.getQuantity(), i.getUnitPrice()))
                .toList());
    }

    private BigDecimal calculateTotal(List<XmlItem> items) {
        return items.stream()
            .map(i -> i.getUnitPrice().multiply(BigDecimal.valueOf(i.getQuantity())))
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}

interface TaxCalculator {
    BigDecimal calculateTax(BigDecimal amount);
}

class VatTaxCalculator implements TaxCalculator {
    private final BigDecimal rate;

    public VatTaxCalculator(BigDecimal rate) {
        this.rate = rate;
    }

    @Override
    public BigDecimal calculateTax(BigDecimal amount) {
        return amount.multiply(rate);
    }
}

@Entity
class InvoiceEntity {
    @Id @GeneratedValue
    private Long id;
    private String customer;
    private LocalDate invoiceDate;
    @ElementCollection
    private List<LineItem> items;

    public InvoiceEntity() {}
    public InvoiceEntity(Long id, String c, LocalDate d, List<LineItem> i) {
        this.id = id; customer = c; invoiceDate = d; items = i;
    }
    // Getters/setters
}

@Embeddable
class LineItem {
    private String description;
    private int quantity;
    private BigDecimal unitPrice;
    
    public LineItem() {}
    public LineItem(String d, int q, BigDecimal u) {
        description = d; quantity = q; unitPrice = u;
    }
    // Getters/setters
}

@Entity
class InvoiceSummary {
    @Id @GeneratedValue
    private Long id;
    private Long invoiceId;
    private BigDecimal totalAmount;
    private BigDecimal totalTax;
    private LocalDateTime processedAt;

    public InvoiceSummary() {}
    public InvoiceSummary(Long i, Long invId, BigDecimal t, BigDecimal tx, LocalDateTime p) {
        id = i; invoiceId = invId; totalAmount = t; totalTax = tx; processedAt = p;
    }
    // Getters/setters
}

interface InvoiceRepository extends JpaRepository<InvoiceEntity, Long> {}
interface SummaryRepository extends JpaRepository<InvoiceSummary, Long> {}

@ControllerAdvice
class GlobalExceptionHandler extends ResponseEntityExceptionHandler {
    @ExceptionHandler(InvoiceProcessingException.class)
    public ResponseEntity<String> handleProcessingError(InvoiceProcessingException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(ex.getMessage());
    }
}

class InvoiceProcessingException extends RuntimeException {
    public InvoiceProcessingException(String message) { super(message); }
}

// XML binding classes
@XmlRootElement(name = "invoice")
@XmlAccessorType(XmlAccessType.FIELD)
class XmlInvoice {
    private String customer;
    private LocalDate date;
    @XmlElement(name = "item")
    private List<XmlItem> items = new ArrayList<>();
    // Getters/setters
}

@XmlAccessorType(XmlAccessType.FIELD)
class XmlItem {
    private String description;
    private int quantity;
    private BigDecimal unitPrice;
    // Getters/setters
}