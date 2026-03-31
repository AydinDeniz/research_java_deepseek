// Backend - Spring Boot Core Components
@SpringBootApplication
@EnableWebSocket
public class CollabEditorApp implements WebSocketConfigurer {

    public static void main(String[] args) {
        SpringApplication.run(CollabEditorApp.class, args);
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(documentWebSocketHandler(), "/ws/docs")
                .setAllowedOrigins("*")
                .withSockJS();
    }

    @Bean
    public WebSocketHandler documentWebSocketHandler() {
        return new DocumentWebSocketHandler();
    }
}

// WebSocket Handler with Operational Transformation
public class DocumentWebSocketHandler extends TextWebSocketHandler {
    private final OTService otService;
    private final Map<String, Session> sessions = new ConcurrentHashMap<>();

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        ClientMessage clientMsg = parseMessage(message.getPayload());
        
        switch (clientMsg.getType()) {
            case "operation":
                Operation transformed = otService.transform(
                    clientMsg.getOperation(),
                    clientMsg.getRevision()
                );
                broadcastOperation(clientMsg.getDocId(), transformed);
                break;
            case "comment":
                handleComment(clientMsg.getDocId(), clientMsg.getComment());
                break;
            case "cursor":
                broadcastCursorPosition(clientMsg.getDocId(), 
                    clientMsg.getUserId(), clientMsg.getPosition());
                break;
        }
    }

    private void broadcastOperation(String docId, Operation operation) {
        sessions.values().forEach(session -> {
            if (session.isOpen()) {
                session.sendMessage(new TextMessage(operation.toJson()));
            }
        });
    }
}

// Operational Transformation Engine
@Service
public class OTService {
    private final DocumentVersionRepository versionRepo;

    public Operation transform(Operation incoming, int baseRevision) {
        List<Operation> concurrentOps = versionRepo.getOperationsSince(baseRevision);
        Operation transformed = incoming;
        
        for (Operation op : concurrentOps) {
            transformed = transformPair(transformed, op);
        }
        return transformed;
    }

    private Operation transformPair(Operation op1, Operation op2) {
        // Implement transformation rules based on OT algorithm
        if (op1.getPosition() <= op2.getPosition()) {
            return op1.withPosition(op1.getPosition() + op2.getLength());
        }
        return op1;
    }
}

// Document Model with Version Control
@Entity
public class Document {
    @Id
    private String id;
    private String content;
    
    @OneToMany(cascade = CascadeType.ALL)
    private List<DocumentVersion> versions = new ArrayList<>();

    @OneToMany(cascade = CascadeType.ALL)
    private List<Comment> comments = new ArrayList<>();

    public void applyOperation(Operation operation) {
        content = operation.applyTo(content);
        versions.add(new DocumentVersion(content, operation.getAuthor()));
    }
}

// Role-Based Access Control
@Configuration
@EnableGlobalMethodSecurity(prePostEnabled = true)
public class SecurityConfig extends WebSecurityConfigurerAdapter {
    
    @Override
    protected void configure(HttpSecurity http) throws Exception {
        http.authorizeRequests()
            .antMatchers("/api/docs/{docId}/edit").hasRole('EDITOR')
            .antMatchers("/api/docs/{docId}/comment").hasRole('COMMENTER')
            .antMatchers("/api/docs/{docId}/view").hasRole('VIEWER')
            .anyRequest().authenticated()
            .and()
            .oauth2ResourceServer().jwt();
    }
}

// Frontend - React Components (Key Parts)
class CollaborativeEditor extends React.Component {
    constructor(props) {
        super(props);
        this.state = {
            content: '',
            comments: [],
            otherCursors: {}
        };
        this.websocket = new WebSocket(`wss://${window.location.host}/ws/docs`);
    }

    handleTextChange(delta) {
        const operation = createOperation(this.state.content, delta);
        this.websocket.send(JSON.stringify({
            type: 'operation',
            docId: this.props.docId,
            operation: operation,
            revision: this.state.currentRevision
        }));
    }

    render() {
        return (
            <div>
                <DocumentContent 
                    content={this.state.content}
                    comments={this.state.comments}
                    cursors={this.state.otherCursors}
                    onChange={this.handleTextChange}
                />
                <CommentSidebar 
                    comments={this.state.comments}
                    onAddComment={this.handleAddComment}
                />
                <VersionHistory 
                    versions={this.props.versions}
                    onRestore={this.handleVersionRestore}
                />
            </div>
        );
    }
}
public class OTEngine {
    public Operation transform(Operation clientOp, List<Operation> serverOps) {
        for (Operation serverOp : serverOps) {
            if (clientOp.position < serverOp.position) {
                serverOp = serverOp.withPosition(serverOp.position + clientOp.text.length());
            } else {
                clientOp = clientOp.withPosition(clientOp.position + serverOp.text.length());
            }
        }
        return clientOp;
    }
}
@Entity
public class DocumentVersion {
    private String content;
    private Instant timestamp;
    private String author;
    private String commitMessage;
    
    @Lob
    private String diff;
}

public class VersionManager {
    public DocumentVersion createVersion(String currentContent, String parentVersionId) {
        String diff = differ.diff(parentVersionId.getContent(), currentContent);
        return new DocumentVersion(currentContent, diff);
    }
}