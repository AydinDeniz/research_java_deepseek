import javax.mail.*;
import javax.mail.internet.*;
import java.util.*;
import java.io.*;
import org.json.JSONObject;
import org.json.JSONArray;

public class EmailSender {
    private final JSONObject config;
    private final Session session;

    public EmailSender(String configPath) throws IOException {
        this.config = loadConfig(configPath);
        this.session = createSession();
    }

    private JSONObject loadConfig(String path) throws IOException {
        String content = new String(Files.readAllBytes(Paths.get(path)));
        return new JSONObject(content);
    }

    private Session createSession() {
        Properties props = new Properties();
        props.put("mail.smtp.host", config.getString("smtp_host"));
        props.put("mail.smtp.port", config.getString("smtp_port"));
        props.put("mail.smtp.auth", "true");
        props.put("mail.smtp.starttls.enable", "true");
        
        return Session.getInstance(props, new Authenticator() {
            @Override
            protected PasswordAuthentication getPasswordAuthentication() {
                return new PasswordAuthentication(
                    config.getString("smtp_username"),
                    config.getString("smtp_password")
                );
            }
        });
    }

    public void sendEmails() throws MessagingException, IOException {
        JSONArray recipients = config.getJSONArray("recipients");
        String template = loadTemplate(config.getString("template_path"));
        
        for (int i = 0; i < recipients.length(); i++) {
            JSONObject recipient = recipients.getJSONObject(i);
            MimeMessage message = createMessage(recipient, template);
            addAttachments(message);
            Transport.send(message);
        }
    }

    private String loadTemplate(String path) throws IOException {
        return new String(Files.readAllBytes(Paths.get(path)));
    }

    private MimeMessage createMessage(JSONObject recipient, String template) 
            throws MessagingException {
        
        MimeMessage message = new MimeMessage(session);
        message.setFrom(new InternetAddress(config.getString("from_email")));
        message.setRecipients(Message.RecipientType.TO, 
            InternetAddress.parse(recipient.getString("email")));
        message.setSubject(config.getString("subject"));
        
        // Replace template variables
        String body = template;
        for (String key : recipient.keySet()) {
            body = body.replace("${" + key + "}", recipient.getString(key));
        }
        
        MimeBodyPart htmlPart = new MimeBodyPart();
        htmlPart.setContent(body, "text/html; charset=utf-8");
        
        Multipart multipart = new MimeMultipart();
        multipart.addBodyPart(htmlPart);
        message.setContent(multipart);
        
        return message;
    }

    private void addAttachments(MimeMessage message) 
            throws MessagingException, IOException {
        
        Multipart multipart = (Multipart) message.getContent();
        
        if (config.has("attachments")) {
            JSONArray attachments = config.getJSONArray("attachments");
            for (int i = 0; i < attachments.length(); i++) {
                String filePath = attachments.getString(i);
                MimeBodyPart attachmentPart = new MimeBodyPart();
                attachmentPart.attachFile(filePath);
                multipart.addBodyPart(attachmentPart);
            }
        }
    }

    public static void main(String[] args) {
        try {
            EmailSender sender = new EmailSender("email_config.json");
            sender.sendEmails();
            System.out.println("Emails sent successfully!");
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}